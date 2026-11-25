"""Scale resolved enemy HP damage reads in Android 1.0.3."""

import struct

from keystone import Ks, KS_ARCH_ARM64, KS_MODE_LITTLE_ENDIAN
from patch_enemy_hp import LATCHED, START_HOOK, START_STUB


CODE_PAGE = 0x7DFF000
PENDING_ATTACK = CODE_PAGE
LATCHED_ATTACK = LATCHED + 12  # Keep clear of the adjacent battle state and speed debug sample.
PAGE_SIZE = 0x1000
FILE_ALIGNMENT = 0x10000

# These four getters read the unit, union, follow-up and individual hit values.
# The owning row remains in x8 or x20, except where the union getter advances x8.
GETTERS = (
    (0x5591844, '00c96ab8', 'mov x11, x8'),
    (0x5591934, '000940b9', 'sub x11, x8, w10, sxtw'),
    (0x5591AC4, '004141b9', 'mov x11, x20'),
    (0x5591BE0, '005141b9', 'mov x11, x20'),
)


def add_executable_page(result):
    """Grow RX within its virtual gap by inserting aligned space in the file."""
    if result[:6] != b'\x7fELF\x02\x01':
        raise ValueError('Expected a little-endian ELF64 library')
    phoff, shoff = struct.unpack_from('<QQ', result, 32)
    phsize, phnum, shsize, shnum = struct.unpack_from('<4H', result, 54)
    if phsize != 56 or shsize != 64 or phoff + phsize * phnum > CODE_PAGE or shoff < CODE_PAGE:
        raise ValueError('Unexpected ELF header layout')
    segments = [(pos, struct.unpack_from('<II6Q', result, pos))
                for pos in range(phoff, phoff + phsize * phnum, phsize)]
    loads = [entry for _, entry in segments if entry[0] == 1]
    if (len(loads) != 2 or loads[0] != (1, 5, 0, 0, 0, CODE_PAGE, CODE_PAGE, FILE_ALIGNMENT)
            or loads[1][:5] != (1, 6, CODE_PAGE, 0x7E0F000, 0x7E0F000)
            or loads[1][7] != FILE_ALIGNMENT or not loads[1][3] <= LATCHED_ATTACK < loads[1][3] + loads[1][6]):
        raise ValueError('Unexpected ELF LOAD layout')
    if not loads[1][3] + loads[1][5] <= LATCHED_ATTACK < 0x857DC00:
        raise ValueError('Attack state must fit in the existing zero-fill alignment')

    result[CODE_PAGE:CODE_PAGE] = bytes(FILE_ALIGNMENT)
    for pos, (kind, flags, offset, address, physical, filesz, memsz, align) in segments:
        if offset >= CODE_PAGE:
            struct.pack_into('<Q', result, pos + 8, offset + FILE_ALIGNMENT)
        if kind == 1 and flags == 5:
            struct.pack_into('<QQ', result, pos + 32, CODE_PAGE + PAGE_SIZE, CODE_PAGE + PAGE_SIZE)
    shoff += FILE_ALIGNMENT
    struct.pack_into('<Q', result, 40, shoff)
    for pos in range(shoff, shoff + shsize * shnum, shsize):
        offset, = struct.unpack_from('<Q', result, pos + 24)
        if offset >= CODE_PAGE:
            struct.pack_into('<Q', result, pos + 24, offset + FILE_ALIGNMENT)


def patch(data):
    result = data if isinstance(data, bytearray) else bytearray(data)
    assembler = Ks(KS_ARCH_ARM64, KS_MODE_LITTLE_ENDIAN)

    def encode(address, instructions):
        return bytes(assembler.asm(instructions, addr=address)[0])

    def put(address, code):
        result[address:address + len(code)] = code

    start_return = START_STUB + 24
    expected = encode(start_return, f'b {START_HOOK + 4:#x}')
    if result[start_return:start_return + 4] != expected:
        raise ValueError('Unexpected battle start trampoline')
    for address, expected, _ in GETTERS:
        if result[address:address + 4] != bytes.fromhex(expected):
            raise ValueError(f'Unexpected damage read at {address:#x}')

    add_executable_page(result)
    struct.pack_into('<I', result, PENDING_ATTACK, 10)
    latch = CODE_PAGE + 4
    start_code = encode(latch, f'''
        ldr w8, {PENDING_ATTACK:#x}
        str w8, [x10, #{LATCHED_ATTACK & 0xfff:#x}]
        b {START_HOOK + 4:#x}
    ''')
    put(latch, start_code)
    put(start_return, encode(start_return, f'b {latch:#x}'))
    first_getter = latch + len(start_code)
    common = first_getter + len(GETTERS) * 12
    for index, (address, original, get_row) in enumerate(GETTERS):
        wrapper = first_getter + index * 12
        put(wrapper, bytes.fromhex(original) + encode(wrapper + 4, f'{get_row}; b {common:#x}'))
        # All four getters have already saved LR and restore it in their epilogue.
        put(address, encode(address, f'bl {wrapper:#x}'))

    code = encode(common, f'''
        cmp w0, #0
        b.le done
        ldrsb w9, [x11, #6]
        sub w9, w9, #40
        cmp w9, #39
        b.hi done
        ldrsb w9, [x11, #7]
        cmp w9, #39
        b.hi done
        adrp x9, {LATCHED_ATTACK & ~0xfff:#x}
        ldr w9, [x9, #{LATCHED_ATTACK & 0xfff:#x}]
        sub w10, w9, #1
        cmp w10, #49
        b.hi done
        cmp w9, #10
        b.eq done
        smull x9, w0, w9
        mov w10, #10
        sdiv x9, x9, x10
        mov w10, #1
        cmp x9, #0
        csel x9, x9, x10, gt
        mov w10, #0x7ffffffe
        cmp x9, x10
        csel x0, x9, x10, lt
        done:
        ret
    ''')
    if common + len(code) > CODE_PAGE + PAGE_SIZE:
        raise ValueError('Attack code exceeds its executable page')
    put(common, code)
    return result
