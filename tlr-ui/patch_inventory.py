"""Process a single inventory grant on the field thread in Android 1.0.3."""

from keystone import Ks, KS_ARCH_ARM64, KS_MODE_LITTLE_ENDIAN

HOOK = 0x7DFF6A4
CODE = 0x7DFFB80
END = 0x7DFFD00
PAYLOAD = 0x7DFF90C
REQUEST = 0x7DFF910
FRAME = 0x7DFF914


def patch(data):
    asm = Ks(KS_ARCH_ARM64, KS_MODE_LITTLE_ENDIAN)
    if data[HOOK:HOOK + 4] != bytes.fromhex('ec120018') or any(data[CODE:END]):
        raise ValueError('Unexpected field tick or inventory code reservation')
    if any(data[PAYLOAD:FRAME + 4]):
        raise ValueError('Inventory command overlaps another field command')
    # x20 is the existing field mailbox. Keep the following teleport poll intact.
    # A positive result is the quantity added; negative values are errors.
    code = bytes(asm.asm(f'''
        ldr w9, {REQUEST:#x}
        ldr w10, [x20, #0x130]
        cmp w9, w10
        b.eq done
        stp x21, x22, [sp, #-48]!
        stp x23, x24, [sp, #16]
        str x30, [sp, #32]
        mov w21, w9
        ldr w10, [x20, #0x104]
        cbz w10, blocked
        ldr w10, [x20, #0x108]
        ldr w11, {FRAME:#x}
        sub w10, w10, w11
        cmp w10, #60
        b.hi blocked
        ldr w10, {PAYLOAD:#x}
        lsr w22, w10, #8
        and w23, w10, #0xff
        sub w11, w23, #1
        cmp w11, #98
        b.hi invalid
        lsr w10, w22, #16
        cmp w10, #127
        b.eq equip
        cmp w10, #136
        b.eq key_item
        sub w10, w10, #137
        cmp w10, #2
        b.hi invalid
        stack_count:
        mov w0, w22
        bl 0x561c72c
        tbnz w0, #31, invalid
        mov w24, w0
        lsr w10, w22, #16
        cmp w10, #136
        b.ne do_grant
        cbz w24, do_grant
        mov w0, wzr
        b acknowledge
        do_grant:
        bl grant
        cbnz w0, native_error
        mov w0, w22
        bl 0x561c72c
        sub w0, w0, w24
        b acknowledge
        key_item:
        cmp w23, #1
        b.ne invalid
        and w11, w22, #0xffff
        sub w10, w11, #111
        cmp w10, #53
        b.ls stack
        sub w10, w11, #226
        cmp w10, #59
        b.hi invalid
        stack:
        b stack_count
        equip:
        cmp w23, #1
        b.ne invalid
        bl grant
        cbnz w0, native_error
        mov w0, #1
        b acknowledge
        grant:
        mov w0, w22
        mov w1, w23
        mov w2, #0
        b 0x560d864
        blocked:
        mov w0, #-3
        b acknowledge
        invalid:
        mov w0, #-2
        b acknowledge
        native_error:
        cmp w0, #1
        mov w0, #-2
        csinc w0, w0, w0, ne
        acknowledge:
        str w0, [x20, #0x134]
        add x9, x20, #0x130
        stlr w21, [x9]
        ldr x30, [sp, #32]
        ldp x23, x24, [sp, #16]
        ldp x21, x22, [sp], #48
        done:
        ldr w12, #0x7dff900
        ret
    ''', addr=CODE)[0])
    if CODE + len(code) > END:
        raise ValueError('Inventory patch exceeds its code reservation')
    data[CODE:CODE + len(code)] = code
    data[HOOK:HOOK + 4] = bytes(asm.asm(f'bl {CODE:#x}', addr=HOOK)[0])
    return data
