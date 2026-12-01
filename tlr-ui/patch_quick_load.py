"""Drive slot 99 through the original title screen and save menu."""
from keystone import Ks, KS_ARCH_ARM64, KS_MODE_LITTLE_ENDIAN

REQUEST = 0x8891CF4  # written from the overlay, read by the game thread
STATE = 0x88841AC  # title accepted (2), loading (3), loaded (4), unavailable (5), confirmed (6)
ACKNOWLEDGED = STATE + 4
CODE = 0x8891D00
LIMIT = 0x8892000


def patch(data):
    if any(data[REQUEST:REQUEST + 4]):
        raise ValueError('Quick Load request overlaps existing data')
    asm = Ks(KS_ARCH_ARM64, KS_MODE_LITTLE_ENDIAN)
    cursor = CODE

    def hook(address, original, source):
        nonlocal cursor
        if data[address:address + 4] != bytes.fromhex(original):
            raise ValueError(f'Unexpected Quick Load instruction at {address:#x}')
        body = bytes(asm.asm(f'''
            adrp x12, {STATE & ~0xfff:#x}
            add x12, x12, #{STATE & 0xfff:#x}
            ldar w13, [x12]
            {source}
        ''', addr=cursor)[0])
        end = cursor + len(body)
        if end > LIMIT or any(data[cursor:end]):
            raise ValueError('Quick Load code overlaps existing data')
        data[cursor:end] = body
        data[address:address + 4] = bytes(asm.asm(f'b {cursor:#x}', addr=address)[0])
        cursor = end

    # Ready title screen: take the existing Continue action.
    hook(0x5B7C4A8, '605e40f9', '''
        cmp w13, #2
        b.eq normal
        cmp w13, #3
        b.eq normal
        ldr w13, {REQUEST:#x}
        stp x14, x15, [sp, #-16]!
        ldr w14, [x12, #4]
        cmp w13, w14
        b.eq unchanged
        add x14, x12, #4
        mov w15, #2
        stlr w15, [x12]
        stlr w13, [x14]
        ldp x14, x15, [sp], #16
        b 0x5b7c600
    unchanged:
        ldp x14, x15, [sp], #16
    normal:
        ldr x0, [x19, #0xb8]
        b 0x5b7c4ac
    '''.format(REQUEST=REQUEST))

    # The native load list is active. Use the same occupied-slot check as
    # a manual selection, then enter its normal progress-window path.
    hook(0x5A113C4, 'a0160036', '''
        cmp w13, #2
        b.ne normal
        ldrb w13, [x19, #0x2ba]
        cbnz w13, normal
        ldr w13, [x19, #0x320]
        cmp w13, #100
        b.lt unavailable
        ldr x13, [x19, #0x318]
        cbz x13, unavailable
        add x13, x13, #0x1000
        ldrb w14, [x13, #3032]
        cbz w14, unavailable
        ldr w14, [x13, #3036]
        tbnz w14, #31, unavailable
        mov w13, #19
        str w13, [x19, #0x2e4]
        mov w13, #4
        str w13, [x19, #0x2e0]
        mov w13, #3
        stlr w13, [x12]
        b 0x5a11854
    unavailable:
        mov w13, #5
        stlr w13, [x12]
    normal:
        tbz w0, #0, no_input
        b 0x5a113c8
    no_input:
        b 0x5a11698
    ''')

    # Both branches continue through the original menu and title flow.
    for address, original, result, displaced in (
        (0x5A1341C, '68e642b9', 4, 'ldr w8, [x19, #0x2e4]'),
        (0x5A131CC, '688e41f9', 5, 'ldr x8, [x19, #0x318]'),
    ):
        hook(address, original, f'''
            cmp w13, #3
            b.ne normal
            mov w13, #{result}
            stlr w13, [x12]
        normal:
            {displaced}
            b {address + 4:#x}
        ''')
    # Confirm the successful load only after the native progress panel is ready.
    hook(0x5A13C04, '605e40f9', '''
        cmp w13, #4
        b.ne normal
        ldrb w13, [x19, #0x2ba]
        cbnz w13, normal
        mov w13, #6
        stlr w13, [x12]
        b 0x5a13c48
    normal:
        ldr x0, [x19, #0xb8]
        b 0x5a13c08
    ''')
    return data
