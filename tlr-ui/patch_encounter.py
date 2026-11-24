"""Override the output of the field encounter builder for Android 1.0.3."""

import struct

from keystone import Ks, KS_ARCH_ARM64, KS_MODE_LITTLE_ENDIAN

HOOK = 0x5746488
PENDING = 0x7DFEF84
STUB = 0x7DFEF90
RX_LIMIT = 0x7DFF000
FORMATION_COUNT = 13695


def patch(data):
    result = bytearray(data)
    if result[HOOK:HOOK + 4] != bytes.fromhex('7f1a0039'):
        raise ValueError('Unexpected encounter builder instruction')
    if any(result[PENDING:RX_LIMIT]):
        raise ValueError('Encounter patch requires unused executable padding')

    phoff, = struct.unpack_from('<Q', result, 32)
    width, count = struct.unpack_from('<HH', result, 54)
    for index in range(count):
        offset = phoff + width * index
        header = struct.unpack_from('<II6Q', result, offset)
        if header[:5] == (1, 5, 0, 0, 0):
            if header[5:7] != (PENDING, PENDING):
                raise ValueError('Apply the HP patch before the encounter patch')
            break
    else:
        raise ValueError('Missing executable ELF segment')

    assembler = Ks(KS_ARCH_ARM64, KS_MODE_LITTLE_ENDIAN)
    trampoline = bytes(assembler.asm(f'b {STUB:#x}', addr=HOOK)[0])
    code = bytes(assembler.asm(f'''
        ldr w8, [x19]
        cmn w8, #1
        b.ne original
        ldr w8, [sp, #8]
        cmp w8, #1
        b.lt original
        adrp x9, {PENDING & ~0xfff:#x}
        ldr w9, [x9, #{PENDING & 0xfff:#x}]
        sub w9, w9, #1
        mov w10, #{FORMATION_COUNT}
        cmp w9, w10
        b.hs original
        ldr x10, [sp]
        cbz x10, original
        strh w9, [x10]
        stur xzr, [x10, #4]
        stur xzr, [x10, #0x14]
        str wzr, [x10, #0x1c]
        mov w8, #1
        str w8, [sp, #8]
        strb wzr, [x19, #5]
        original:
        strb wzr, [x19, #6]
        b {HOOK + 4:#x}
    ''', addr=STUB)[0])
    end = STUB + len(code)
    if end > RX_LIMIT:
        raise ValueError('Encounter patch exceeds unused executable padding')
    result[HOOK:HOOK + 4] = trampoline
    result[STUB:end] = code
    struct.pack_into('<QQ', result, offset + 32, end, end)
    return result
