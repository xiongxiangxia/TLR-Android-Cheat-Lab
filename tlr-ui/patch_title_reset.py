"""Queue the native controller soft reset from the overlay."""

from keystone import Ks, KS_ARCH_ARM64, KS_MODE_LITTLE_ENDIAN

from patch_teleport import MAILBOX


HOOK = 0x57F4DE0
STUB = 0x7DFFE00
LIMIT = 0x7DFFE40
REQUEST = 0x7DFF908
ACKNOWLEDGED = MAILBOX + 0x110


def patch(data):
    if data[HOOK:HOOK + 4] != bytes.fromhex('c80a1037') or any(data[STUB:LIMIT]):
        raise ValueError('Unexpected native soft-reset hook or code reservation')
    asm = Ks(KS_ARCH_ARM64, KS_MODE_LITTLE_ENDIAN)
    stub = bytes(asm.asm(f'''
        ldr w10, {REQUEST:#x}
        adrp x11, {ACKNOWLEDGED & ~0xfff:#x}
        ldr w12, [x11, #{ACKNOWLEDGED & 0xfff:#x}]
        eor w12, w12, w10
        cbz w12, original
        str w10, [x11, #{ACKNOWLEDGED & 0xfff:#x}]
        ldr x10, [x21]
        orr x10, x10, #0x40000000000
        str x10, [x21]
        orr w8, w8, #4
        original:
        tbnz w8, #2, reset
        b {HOOK + 4:#x}
        reset:
        b 0x57f4f38
    ''', addr=STUB)[0])
    if STUB + len(stub) > LIMIT:
        raise ValueError('Title reset exceeds its code reservation')
    data[STUB:STUB + len(stub)] = stub
    data[HOOK:HOOK + 4] = bytes(asm.asm(f'b {STUB:#x}', addr=HOOK)[0])
    return data
