"""Install opt-in, battle-only emergency protection for training mode.

The user-selected attack multiplier is kept separately. While Auto Training
is enabled, the damage reader temporarily substitutes 0.1 when necessary.
"""
from keystone import Ks, KS_ARCH_ARM64, KS_MODE_LITTLE_ENDIAN

FLAG = 0x7DFF1B0
START_RESET = 0x7DFF1B4
END_RESET = 0x7DFF1C0
MAILBOX_RESET = 0x7DFFB3C
END_MAILBOX_RESET = MAILBOX_RESET + 32
HOOK = 0x7DFF058
STUB = 0x7DFF560
STUB_LIMIT = 0x7DFF600
SECOND = 0x7DFFD18
SECOND_LIMIT = 0x7DFFD80
FORCE = 0x7DFF3A0
FORCE_LIMIT = 0x7DFF400
DONE = FORCE_LIMIT - 4
DECIDE = FORCE + 0x20


def patch(data):
    asm = Ks(KS_ARCH_ARM64, KS_MODE_LITTLE_ENDIAN)
    encode = lambda addr, code: bytes(asm.asm(code, addr=addr)[0])
    if data[HOOK:HOOK + 4] != bytes.fromhex('49fdff18'):
        raise ValueError('Unexpected enemy damage multiplier read')
    if (any(data[FLAG:FLAG + 4]) or any(data[STUB:STUB_LIMIT])
            or any(data[START_RESET:END_RESET + 12]) or any(data[SECOND:SECOND_LIMIT])
            or any(data[FORCE:FORCE_LIMIT]) or any(data[MAILBOX_RESET:END_MAILBOX_RESET + 20])):
        raise ValueError('Training protection overlaps existing code')
    if data[0x7DFEEDC:0x7DFEEE0] != encode(0x7DFEEDC, 'stp d9, d8, [sp, #-0x70]!'):
        raise ValueError('Unexpected battle-start stub')
    if data[0x7DFEF60:0x7DFEF64] != encode(0x7DFEF60, 'stp x24, x23, [sp, #-0x40]!'):
        raise ValueError('Unexpected battle-end stub')
    data[START_RESET:END_RESET] = encode(START_RESET, f'''
        str wzr, [x10, #0xbf4]
        b #{MAILBOX_RESET:#x}
        nop
    ''')
    data[END_RESET:END_RESET + 12] = encode(END_RESET, f'''
        str wzr, [x8, #0xbf4]
        b #{END_MAILBOX_RESET:#x}
        nop
    ''')
    mailbox_reset = encode(MAILBOX_RESET, '''
        adrp x16, #0x8884000
        str xzr, [x16, #0x200]
        str wzr, [x16, #0x21c]
        ldr w17, [x16, #0x214]
        add w17, w17, #1
        str w17, [x16, #0x214]
        stp d9, d8, [sp, #-0x70]!
        b #0x7dfeee0
        adrp x16, #0x8884000
        str xzr, [x16, #0x200]
        str wzr, [x16, #0x21c]
        stp x24, x23, [sp, #-0x40]!
        b #0x7dfef64
    ''')
    if len(mailbox_reset) != END_MAILBOX_RESET + 20 - MAILBOX_RESET:
        raise ValueError('Unexpected training mailbox reset length')
    data[MAILBOX_RESET:END_MAILBOX_RESET + 20] = mailbox_reset
    data[0x7DFEEDC:0x7DFEEE0] = encode(0x7DFEEDC, f'b #{START_RESET:#x}')
    data[0x7DFEF60:0x7DFEF64] = encode(0x7DFEF60, f'b #{END_RESET:#x}')
    code = encode(STUB, f'''
        ldr w9, #0x7dff000
        ldr w12, #{FLAG:#x}
        cbz w12, #{DONE:#x}
        adrp x12, #0x857d000
        ldr w12, [x12, #0xbe4]
        cbz w12, #{DONE:#x}
        adrp x13, #0x857d000
        str wzr, [x13, #0xbf4]
        adrp x12, #0x8884000
        ldr w12, [x12, #0x21c]
        cbnz w12, #{FORCE:#x}
        adrp x12, #0x8501000
        ldr x12, [x12, #0xfb0]
        cbz x12, #{DONE:#x}
        ldr x12, [x12]
        cbz x12, #{DONE:#x}
        ldr x12, [x12, #0x28]
        cbz x12, #{DONE:#x}
        ldr x12, [x12, #0x28]
        cbz x12, #{DONE:#x}
        add x13, x12, #0x3, lsl #12
        add x13, x13, #0xb00
        ldr w14, [x13, #8]
        cmp w14, #700
        b.ne #{DONE:#x}
        ldr w14, [x13, #12]
        cmp w14, #8
        b.lo #{DONE:#x}
        b #{SECOND:#x}
    ''')
    second = encode(SECOND, f'''
        ldr x13, [x13, #0x30]
        cbz x13, #{DONE:#x}
        mov w14, #0
        mov w15, #0
        mov w16, #8
        mov w12, wzr
        loop:
        ldrb w17, [x13]
        cbz w17, next
        ldr w17, [x13, #0x120]
        ldr w10, [x13, #0x184]
        tst w10, #6
        csel w17, w17, wzr, eq
        cmp w17, #0
        b.le down
        add w14, w14, #1
        ldr w10, [x13, #0x124]
        add x17, x17, x17, lsl #1
        cmp x17, x10
        cinc w12, w12, ls
        b next
        down:
        add w15, w15, #1
        next:
        add x13, x13, #700
        subs w16, w16, #1
        b.ne loop
        b #{DECIDE:#x}
    ''')
    decide = encode(DECIDE, f'''
        cbz w14, #{DONE:#x}
        cmp w14, w12
        b.eq #{FORCE:#x}
        cbz w15, #{DONE:#x}
        cmp w14, #1
        b.eq #{FORCE:#x}
        cmp w14, #2
        b.ne #{DONE:#x}
        cbz w12, #{DONE:#x}
        b #{FORCE:#x}
    ''')
    force = encode(FORCE, f'''
        adrp x13, #0x857d000
        mov w14, #1
        str w14, [x13, #0xbf4]
        cmp w9, #1
        b.ls #{DONE:#x}
        mov w9, #1
        b #{DONE:#x}
    ''')
    if (STUB + len(code) > STUB_LIMIT or SECOND + len(second) > SECOND_LIMIT
            or FORCE + len(force) > DECIDE or DECIDE + len(decide) > DONE):
        raise ValueError(f'Training protection is too large: {len(code)} + {len(second)} bytes')
    data[STUB:STUB + len(code)] = code
    data[SECOND:SECOND + len(second)] = second
    data[FORCE:FORCE + len(force)] = force
    data[DECIDE:DECIDE + len(decide)] = decide
    data[DONE:DONE + 4] = encode(DONE, f'b #{HOOK + 4:#x}')
    data[HOOK:HOOK + 4] = encode(HOOK, f'b #{STUB:#x}')
    return data
