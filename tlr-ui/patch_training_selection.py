"""Publish a ready battle command list and consume a generation-matched choice."""
from keystone import Ks, KS_ARCH_ARM64, KS_MODE_LITTLE_ENDIAN

from patch_teleport import MAILBOX
from patch_training_emergency import FLAG

CAPTURE_HOOK = 0x584B348
GATE_HOOK = 0x584FE10
CAPTURE = 0x7DFF1D8
MANUAL_HOOK = 0x584FE08
MANUAL = 0x7DFF1EC
GATE = 0x7DFF890
APPLY = 0x7DFF7F8
AUTO_TICK = 0x7DFF1A0
REPLY = 0x7DFF198


def patch(data):
    asm = Ks(KS_ARCH_ARM64, KS_MODE_LITTLE_ENDIAN)

    def encode(address, code):
        return bytes(asm.asm(code, addr=address)[0])

    def put(address, limit, source):
        code = encode(address, source)
        if address + len(code) > limit or any(data[address:address + len(code)]):
            raise ValueError(f'Training selector exceeds reservation at {address:#x}: {len(code)}')
        data[address:address + len(code)] = code

    def replace(address, expected, source):
        if data[address:address + 4] != bytes.fromhex(expected):
            raise ValueError(f'Unexpected training hook at {address:#x}')
        data[address:address + 4] = encode(address, source)

    # At this comparison w8 is the highlighted target union ID. w21 is
    # the ID of the first target block. Preserve the original flags.
    put(CAPTURE, MANUAL, f'''
        adrp x9, #{MAILBOX:#x}
        str w8, [x9, #0x20c]
        str xzr, [x9, #0x200]
        cmp w21, w8
        b #0x584b34c
    ''')
    replace(CAPTURE_HOOK, 'bf02086b', f'b #{CAPTURE:#x}')

    # Retire any pending reply before the player manually confirms.
    put(MANUAL, 0x7DFF200, f'''
        cbz w8, no_press
        adrp x9, #{MAILBOX:#x}
        str xzr, [x9, #0x200]
        b #0x584fe14
        no_press:
        b #0x584fe0c
    ''')
    replace(MANUAL_HOOK, '68000037', f'b #{MANUAL:#x}')

    # Manual confirm branches directly to fe14, which bypasses the gate.
    # The window pointer is only published while the command list is ready.
    put(GATE, 0x7DFF900, f'''
        cbz w8, manual
        ldr w8, #{FLAG:#x}
        cbz w8, manual
        adrp x8, #{MAILBOX:#x}
        ldr x9, [x8, #0x200]
        cmp x9, x19
        ldr w10, [x8, #0x208]
        b.eq check_reply
        add w10, w10, #16
        cbnz w10, publish
        mov w10, #16
        publish:
        str w10, [x8, #0x208]
        dmb ishst
        str x19, [x8, #0x200]
        b manual
        check_reply:
        ldr w11, #{REPLY:#x}
        and w12, w11, #0xfffffff0
        cmp w12, w10
        b.ne manual
        b #{APPLY:#x}
        manual:
        b #0x584fe94
    ''')
    replace(GATE_HOOK, '28040034', f'b #{GATE:#x}')

    put(APPLY, 0x7DFF850, f'''
        and w1, w11, #7
        ldr w9, [x19, #0x2d8]
        cmp w1, w9
        b.hs invalid
        ldr x9, [x19, #0x2d0]
        cbz x9, invalid
        mov w10, #104
        umaddl x9, w1, w10, x9
        ldrb w10, [x9, #0x3e]
        cbnz w10, invalid
        ubfx w10, w11, #3, #1
        str w10, [x8, #0x21c]
        str xzr, [x8, #0x200]
        ldr x9, [x19]
        ldr x9, [x9, #0x438]
        mov x0, x19
        blr x9
        b #0x584fe14
        invalid:
        b #0x584fe94
    ''')
    put(AUTO_TICK, FLAG, f'''
        ldr w8, #{FLAG:#x}
        strb w8, [x0, #0x398]
        stp d9, d8, [sp, #-0x60]!
        b #0x584eee0
    ''')
    replace(0x584EEDC, 'e923ba6d', f'b #{AUTO_TICK:#x}')
    return data
