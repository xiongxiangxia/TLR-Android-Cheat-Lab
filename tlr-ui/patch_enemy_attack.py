"""Scale resolved enemy HP damage reads in Android 1.0.3."""

import struct

from keystone import Ks, KS_ARCH_ARM64, KS_MODE_LITTLE_ENDIAN
from patch_enemy_hp import LATCHED


CODE_PAGE = 0x7DFF000
PENDING_ATTACK = CODE_PAGE
LATCHED_ATTACK = LATCHED + 12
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

    for address, expected, _ in GETTERS:
        if result[address:address + 4] != bytes.fromhex(expected):
            raise ValueError(f'Unexpected damage read at {address:#x}')

    add_executable_page(result)
    struct.pack_into('<I', result, PENDING_ATTACK, 10)
    first_getter = CODE_PAGE + 4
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
        ldr w9, {PENDING_ATTACK:#x}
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
    # Check the leader's Check Arts flag before automatic Arcana changes the
    # union's already selected commands. The ordinary command list has its own check.
    arcana_hook, arcana_stub, arcana_limit = 0x562C320, CODE_PAGE + 0xA0, CODE_PAGE + 0x180
    if common + len(code) > arcana_stub or any(result[arcana_stub:arcana_limit]):
        raise ValueError('Arcana check overlaps existing code')
    if result[arcana_hook:arcana_hook + 4] != encode(arcana_hook, 'bl 0x562dd10'):
        raise ValueError('Unexpected automatic Arcana call')
    code = encode(arcana_stub, '''
        stp x19, x20, [sp, #-32]!
        str x30, [sp, #16]
        mov w19, w0
        bl 0x562dd10
        mov w20, w0
        sub w8, w20, #1858
        cmp w8, #24
        b.ls group
        sub w8, w20, #2755
        cmp w8, #4
        b.hi done
        group:
        mov w9, #5
        udiv w10, w8, w9
        msub w8, w10, w9, w8
        sub w8, w20, w8
        str w8, [sp, #24]
        mov w0, w19
        mov w1, wzr
        bl 0x55db40c
        cmp w0, #39
        b.hi done
        bl 0x55f1988
        cmp w0, #403
        b.hi done
        bl 0x564d670
        adrp x8, #0x8501000
        ldr x8, [x8, #0xfb0]
        ldr x8, [x8]
        ldr x8, [x8, #0x28]
        ldr x8, [x8, #0x28]
        ldr w9, [x8, #0x3f8c]
        cmp w0, w9
        b.hs done
        ldr w9, [x8, #0x3f88]
        ldr x8, [x8, #0x3fb0]
        umaddl x8, w0, w9, x8
        ldr w9, [sp, #24]
        add x10, x8, #0x320
        mov w11, #200
        mov w14, w20
        scan:
        ldrh w12, [x8], #2
        ldrb w13, [x10], #1
        sub w12, w12, w9
        cmp w12, #4
        b.hi next
        cmp w13, #1
        b.ne done
        mov w14, #-1
        next:
        subs w11, w11, #1
        b.ne scan
        mov w20, w14
        done:
        mov w0, w20
        ldr x30, [sp, #16]
        ldp x19, x20, [sp], #32
        ret
    ''')
    if arcana_stub + len(code) > arcana_limit:
        raise ValueError('Arcana check exceeds its reservation')
    put(arcana_stub, code)
    put(arcana_hook, encode(arcana_hook, f'bl {arcana_stub:#x}'))

    setting = CODE_PAGE + 0x180
    if any(result[setting:setting + 4]):
        raise ValueError('Growth setting overlaps existing code')
    # Boost arts and skill growth, plus weapon and shield growth at settlement.
    # These routines receive the newly earned growth in w2.
    growth_awards = (
        (0x56076DC, 'fa67bba9', 'stp x26, x25, [sp, #-0x50]!'),  # Equipment
        (0x5662B3C, 'f85fbca9', 'stp x24, x23, [sp, #-0x40]!'),  # Combat arts
        (0x56652B4, 'f85fbca9', 'stp x24, x23, [sp, #-0x40]!'),  # Weapon skills
        (0x5667688, 'f85fbca9', 'stp x24, x23, [sp, #-0x40]!'),  # Wield styles
        (0x566A77C, 'f85fbca9', 'stp x24, x23, [sp, #-0x40]!'),  # Item arts
        (0x566B4FC, 'f85fbca9', 'stp x24, x23, [sp, #-0x40]!'),  # Item skills
        (0x566DF7C, 'f85fbca9', 'stp x24, x23, [sp, #-0x40]!'),  # Mystic arts
        (0x5670EB4, 'f85fbca9', 'stp x24, x23, [sp, #-0x40]!'),  # Mystic skills
    )
    stub = CODE_PAGE + 0xE40
    growth_limit = CODE_PAGE + 0xF00
    if any(result[stub:growth_limit]):
        raise ValueError('Growth code overlaps existing code')
    scaler = stub + 16 * len(growth_awards)
    for address, expected, original in growth_awards:
        if result[address:address + 4] != bytes.fromhex(expected):
            raise ValueError(f'Unexpected growth instruction at {address:#x}')
        code = encode(stub, f'''
            adr x17, resume
            b {scaler:#x}
            resume:
            {original}
            b {address + 4:#x}
        ''')
        if len(code) != 16:
            raise ValueError('Unexpected growth wrapper size')
        put(stub, code)
        put(address, encode(address, f'b {stub:#x}'))
        stub += len(code)
    code = encode(scaler, f'''
        ldr w8, {setting:#x}
        cbz w8, done
        cmp w2, #0
        b.le done
        smull x8, w2, w8
        mov w9, #0xfffff
        cmp x8, x9
        csel x2, x8, x9, lt
        done:
        br x17
    ''')
    if scaler + len(code) > growth_limit:
        raise ValueError('Growth code exceeds its reservation')
    put(scaler, code)
    return result
