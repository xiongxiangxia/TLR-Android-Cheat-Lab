"""Verify in the packaged native code that both saved slots restore once."""
import struct
import sys
from zipfile import ZipFile

from unicorn import Uc, UC_ARCH_ARM64, UC_MODE_ARM, UC_PROT_READ, UC_PROT_EXEC
from unicorn.arm64_const import UC_ARM64_REG_X20
from patch_teleport import MAILBOX, RESTORE_PAYLOAD, RESTORE_REQUEST

with ZipFile(sys.argv[1]) as apk:
    library = apk.read('lib/arm64-v8a/libUE4.so')
vm = Uc(UC_ARCH_ARM64, UC_MODE_ARM)
page = RESTORE_PAYLOAD & ~0xfff
vm.mem_map(page, 0x1000)
vm.mem_write(page, library[page:page + 0x1000])
vm.mem_protect(page, 0x1000, UC_PROT_READ | UC_PROT_EXEC)
vm.mem_map(MAILBOX, 0x1000)
vm.reg_write(UC_ARM64_REG_X20, MAILBOX)

for slot, request in ((0, 2), (1, 5)):
    destination = MAILBOX + 0x80 * slot
    payload = bytes(range(slot, slot + 48))
    vm.mem_write(RESTORE_PAYLOAD, payload)
    vm.mem_write(RESTORE_REQUEST, struct.pack('<I', request))
    vm.emu_start(0x7DFF620, 0x7DFF624, count=25)
    assert vm.mem_read(destination, 48) == payload
    assert vm.mem_read(destination + 68, 4) == b'\x01\x00\x00\x00'
    assert vm.mem_read(MAILBOX + 0x218, 4) == struct.pack('<I', request)
    vm.mem_write(destination + 68, bytes(4))
    vm.emu_start(0x7DFF620, 0x7DFF624, count=25)
    assert vm.mem_read(destination + 68, 4) == bytes(4)

print('Both saved positions restored via native staging, with duplicate requests ignored.')
