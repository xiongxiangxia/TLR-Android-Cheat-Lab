"""Exercise the training gate with real ARM64 instructions and a fake menu."""
import struct
import sys
from zipfile import ZipFile

from unicorn import Uc, UC_ARCH_ARM64, UC_HOOK_CODE, UC_MODE_ARM
from unicorn.arm64_const import UC_ARM64_REG_W1, UC_ARM64_REG_W8, UC_ARM64_REG_X19

from patch_training_selection import GATE_HOOK, MANUAL_HOOK, FLAG, MAILBOX, REPLY

with ZipFile(sys.argv[1]) as apk:
    library = apk.read('lib/arm64-v8a/libUE4.so')
vm = Uc(UC_ARCH_ARM64, UC_MODE_ARM)
for page in (GATE_HOOK & ~0xfff, FLAG & ~0xfff):
    vm.mem_map(page, 0x1000)
    vm.mem_write(page, library[page:page + 0x1000])
for page in (MAILBOX, 0x10000, 0x11000):
    vm.mem_map(page, 0x1000)
# Simulate the game's SelectItem virtual call. Return without touching any state.
vm.mem_write(0x11800, bytes.fromhex('c0035fd6'))
put = lambda address, value: vm.mem_write(address, struct.pack('<I', value))
put_pointer = lambda address, value: vm.mem_write(address, struct.pack('<Q', value))
get = lambda address: struct.unpack('<I', vm.mem_read(address, 4))[0]
window = 0x10000
items = 0x11400
put_pointer(window, 0x11000)
put_pointer(0x11438, 0x11800)
put_pointer(window + 0x2d0, items)
put(window + 0x2d8, 3)
vm.reg_write(UC_ARM64_REG_X19, window)
stop = []
def trace(vm, address, _size, _data):
    if address in (0x584fe14, 0x584fe94):
        stop.append(address)
        vm.emu_stop()
vm.hook_add(UC_HOOK_CODE, trace)
def gate(flag, auto=1):
    put(FLAG, flag)
    vm.reg_write(UC_ARM64_REG_W8, auto)
    vm.emu_start(GATE_HOOK, 0x5850000, count=100)
    return stop.pop()

assert gate(0, 0) == 0x584fe94
assert gate(0) == 0x584fe94
assert gate(1) == 0x584fe94
generation = get(MAILBOX + 0x208)
assert generation == 16
assert get(MAILBOX + 0x200) == window
put(REPLY, (generation + 16) | 1)
assert gate(1) == 0x584fe94
put(REPLY, generation | 3)
assert gate(1) == 0x584fe94
vm.mem_write(items + 104 + 0x3e, b'\x01')
put(REPLY, generation | 1)
assert gate(1) == 0x584fe94
vm.mem_write(items + 104 + 0x3e, b'\x00')
assert gate(1) == 0x584fe14
assert vm.reg_read(UC_ARM64_REG_W1) == 1
assert get(MAILBOX + 0x200) == 0
assert gate(1) == 0x584fe94
assert get(MAILBOX + 0x208) == generation + 16
vm.reg_write(UC_ARM64_REG_W8, 1)
vm.emu_start(MANUAL_HOOK, 0x5850000, count=100)
assert stop.pop() == 0x584fe14
assert get(MAILBOX + 0x200) == 0
print('Training gate verified: manual, disabled, stale reply, range, blocked, and valid choice.')
