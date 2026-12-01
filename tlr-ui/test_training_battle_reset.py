"""Emulate real battle start/end stubs against the original APK library."""
import struct
import sys
from zipfile import ZipFile
from unicorn import Uc, UC_ARCH_ARM64, UC_MODE_ARM
from unicorn.arm64_const import UC_ARM64_REG_SP
from patch_enemy_hp import patch, START_HOOK, END_HOOK, IN_BATTLE, TRAINING_EMERGENCY
from patch_training_emergency import patch as training_patch

with ZipFile(sys.argv[1]) as apk:
    library = apk.read('lib/arm64-v8a/libUE4.so')
if library[START_HOOK:START_HOOK + 4] == bytes.fromhex('e923b96d'):
    library = patch(library)
    library[0x7DFF000:0x7E00000] = bytes(0x1000)
    library[0x7DFF058:0x7DFF05C] = bytes.fromhex('49fdff18')
    training_patch(library)
vm = Uc(UC_ARCH_ARM64, UC_MODE_ARM)
for page in {START_HOOK & ~0xfff, END_HOOK & ~0xfff, 0x7dfe000, 0x7dff000, 0x857d000}:
    vm.mem_map(page, 0x1000)
    if page != 0x857d000:
        vm.mem_write(page, bytes(library[page:page + 0x1000]))
vm.mem_map(0x10000, 0x1000)
vm.mem_map(0x8884000, 0x1000)
put = lambda address, value: vm.mem_write(address, struct.pack('<I', value))
get = lambda address: struct.unpack('<I', vm.mem_read(address, 4))[0]
for hook, expected in ((START_HOOK, 1), (END_HOOK, 0)):
    put(TRAINING_EMERGENCY, 1)
    put(0x8884200, 1)
    vm.reg_write(UC_ARM64_REG_SP, 0x10800)
    vm.emu_start(hook, hook + 4, count=30)
    assert get(TRAINING_EMERGENCY) == 0
    assert get(0x8884200) == 0
    assert get(0x8884214) == 1
    assert get(IN_BATTLE) == expected
vm.reg_write(UC_ARM64_REG_SP, 0x10800)
vm.emu_start(START_HOOK, START_HOOK + 4, count=30)
assert get(0x8884214) == 2
print('Two battle starts and an end verified: sequence, battle flag, request and emergency state.')
