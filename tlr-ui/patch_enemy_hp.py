"""Add per-battle enemy HP settings to the known Android 1.0.3 library."""

import argparse
from pathlib import Path
import struct

from keystone import Ks, KS_ARCH_ARM64, KS_MODE_LITTLE_ENDIAN


LIBRARY = 'lib/arm64-v8a/libUE4.so'
RX_END = 0x7DFEEC7
RX_LIMIT = 0x7DFF000
START_STUB = 0x7DFEED0
HP_STUB = 0x7DFEF00
END_STUB = 0x7DFEF60
PENDING = 0x7DFEF80
LATCHED = 0x857DBE0  # Zero-fill alignment before .bss inside the writable PT_LOAD.
IN_BATTLE = LATCHED + 4
START_HOOK = 0x572F78C
END_HOOK = 0x5731934
HP_HOOK = 0x55EABA8


def patch(data):
    code = Ks(KS_ARCH_ARM64, KS_MODE_LITTLE_ENDIAN)
    original = bytes(data)
    result = bytearray(data)

    def put(address, text):
        encoded = bytes(code.asm(text, addr=address)[0])
        result[address:address + len(encoded)] = encoded
        return address + len(encoded)

    def redirect(address, expected, target):
        if original[address:address + 4] != bytes.fromhex(expected):
            raise ValueError(f'Unexpected instruction at {address:#x}')
        put(address, f'b {target:#x}')

    if any(original[RX_END:RX_LIMIT]):
        raise ValueError('Expected empty executable segment padding')
    phoff, = struct.unpack_from('<Q', data, 32)
    entsize, count = struct.unpack_from('<HH', data, 54)
    rx = rw = None
    for i in range(count):
        pos = phoff + i * entsize
        entry = struct.unpack_from('<IIQQQQQQ', data, pos)
        if entry[:3] == (1, 5, 0):
            rx = pos, entry
        if entry[:2] == (1, 6):
            rw = entry
    if rx is None or rw is None or rx[1][3:7] != (0, 0, RX_END, RX_END):
        raise ValueError('Unexpected ELF executable segment')
    if not rw[3] + rw[5] == LATCHED < rw[3] + rw[6]:
        raise ValueError('Unexpected ELF writable segment')

    redirect(START_HOOK, 'e923b96d', START_STUB)
    end = put(START_STUB, f'''
        adrp x10, {IN_BATTLE & ~0xfff:#x}
        mov w8, #1
        str w8, [x10, #{IN_BATTLE & 0xfff:#x}]
        adrp x9, {PENDING & ~0xfff:#x}
        ldr w8, [x9, #{PENDING & 0xfff:#x}]
        str w8, [x10, #{LATCHED & 0xfff:#x}]
        stp d9, d8, [sp, #-0x70]!
        b {START_HOOK + 4:#x}
    ''')
    if end > HP_STUB:
        raise ValueError('Battle-start code overlaps HP code')

    redirect(HP_HOOK, 'e203002a', HP_STUB)
    end = put(HP_STUB, f'''
        mov w2, w0
        cmp w0, #0
        b.le done
        adrp x9, {LATCHED & ~0xfff:#x}
        ldr w8, [x9, #{LATCHED & 0xfff:#x}]
        sub w9, w8, #1
        cmp w9, #99
        b.hi done
        cmp w8, #10
        b.eq done
        smull x8, w0, w8
        mov w9, #10
        sdiv x8, x8, x9
        mov w9, #1
        cmp x8, #0
        csel x8, x8, x9, gt
        movz w9, #0xae14
        movk w9, #0x147, lsl #16
        cmp x8, x9
        csel x2, x8, x9, lt
        done:
        b {HP_HOOK + 4:#x}
    ''')
    if end > END_STUB:
        raise ValueError('HP code overlaps battle-end code')
    redirect(END_HOOK, 'f85fbca9', END_STUB)
    end = put(END_STUB, f'''
        adrp x8, {IN_BATTLE & ~0xfff:#x}
        str wzr, [x8, #{IN_BATTLE & 0xfff:#x}]
        stp x24, x23, [sp, #-0x40]!
        b {END_HOOK + 4:#x}
    ''')
    if end > PENDING:
        raise ValueError('Battle-end code overlaps pending setting')
    struct.pack_into('<I', result, PENDING, 10)
    struct.pack_into('<QQ', result, rx[0] + 32, PENDING + 4, PENDING + 4)
    return result


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('source', type=Path)
    parser.add_argument('destination', type=Path)
    args = parser.parse_args()
    args.destination.write_bytes(patch(args.source.read_bytes()))
