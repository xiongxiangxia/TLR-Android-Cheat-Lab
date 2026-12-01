"""Submit Quick Save on the field thread and poll the stock async result."""
from keystone import Ks, KS_ARCH_ARM64, KS_MODE_LITTLE_ENDIAN
from patch_party_presets import BASE
from patch_inventory import HOOK

SUBMIT = BASE + 0x1900
RESULT = BASE + 0x1B00
DISPATCH = BASE + 0x1B20
REQUEST = BASE + 0x1CF0
SET_SAVE_INFO = 0x5BEC008
REQUEST_SAVE = 0x5BED464
GET_SAVE_RESULT = 0x5BED7B4


def patch(data):
    asm = Ks(KS_ARCH_ARM64, KS_MODE_LITTLE_ENDIAN)

    def encode(address, source):
        return bytes(asm.asm(source, addr=address)[0])

    if data[HOOK:HOOK + 4] != encode(HOOK, f'bl {BASE:#x}'):
        raise ValueError("Quick Save requires the party field dispatcher")
    helpers = assemble()
    helpers[DISPATCH] = encode(DISPATCH, f'''
        stp x19, x30, [sp, #-32]!
        str x21, [sp, #16]
        ldr w21, {REQUEST:#x}
        ldr w8, [x20, #0x1a0]
        cmp w21, w8
        b.eq finish
        ldr w8, [x20, #0x1a8]
        cbnz w8, poll
        adrp x8, #0x882f000
        ldr w9, [x8, #8]
        cbz w9, submit
        ldrb w9, [x8, #0x18]
        cbz w9, failure
        submit:
        mov x0, x19
        mov w1, #99
        bl {SUBMIT:#x}
        cmp w0, #1
        b.ne complete
        str w0, [x20, #0x1a8]
        poll:
        bl {RESULT:#x}
        cbz w0, finish
        cmp w0, #1
        b.eq complete
        failure:
        mov w0, #2
        complete:
        str wzr, [x20, #0x1a8]
        str w0, [x20, #0x1a4]
        add x8, x20, #0x1a0
        stlr w21, [x8]
        finish:
        ldr x21, [sp, #16]
        ldp x19, x30, [sp], #32
        b {BASE:#x}
    ''')
    for address, code in helpers.items():
        if address + len(code) > REQUEST or any(data[address:address + len(code)]):
            raise ValueError("Quick Save code overlaps existing data")
        data[address:address + len(code)] = code
    if any(data[REQUEST:REQUEST + 4]):
        raise ValueError("Quick Save request location is occupied")
    data[HOOK:HOOK + 4] = encode(HOOK, f'bl {DISPATCH:#x}')
    return data


def assemble():
    asm = Ks(KS_ARCH_ARM64, KS_MODE_LITTLE_ENDIAN)
    # x0 is the current field, w1 is the caller-selected slot. Return 0 for
    # blocked, 1 for submitted, or the native request's error result.
    submit = bytes(asm.asm(f'''
        cbz x0, blocked
        cmp w1, #99
        b.hi blocked
        ldr w8, [x0, #0x1cc]
        ldr w9, [x0, #0x24c]
        orr w8, w8, w9
        ldr w9, [x0, #0x2f0]
        orr w8, w8, w9
        ldrh w9, [x0, #0xb88]
        orr w8, w8, w9
        adrp x9, #0x857d000
        ldr w9, [x9, #0xbe4]
        orr w8, w8, w9
        cbnz w8, field_blocked
        adrp x9, #0x852d000
        ldr x9, [x9, #0xa8]
        cbz x9, blocked
        ldr x9, [x9]
        cbz x9, blocked
        // Inspect existing menu state without opening or creating a window.
        ldr x10, [x9, #0x90]
        cbz x10, inspect_equipment
        ldr w11, [x10, #0x34]
        cmp w11, #0
        b.gt load_menu_blocked
        ldr w11, [x10, #0x7c]
        cbnz w11, menu_blocked
        inspect_equipment:
        ldr x10, [x9, #0x98]
        cbz x10, ready
        // The object and its window ID can persist when the panel is closed.
        // Ask the native window manager whether the panel is actually open.
        stp x0, x1, [sp, #-32]!
        stp x9, x30, [sp, #16]
        ldr w1, [x10, #0x50]
        bl check_party_window
        mov w11, w0
        ldp x9, x30, [sp, #16]
        ldp x0, x1, [sp], #32
        cbnz w11, equipment_blocked
        ready:
        sub sp, sp, #176
        stp x19, x20, [sp, #144]
        stp x29, x30, [sp, #160]
        mov x19, x9
        mov w20, w1
        mov w0, wzr
        bl 0x5700ee8
        cbz x0, no_metadata
        ldrb w3, [x0, #6]
        mov x0, sp
        mov w1, w20
        adr x2, empty_name
        bl {SET_SAVE_INFO:#x}
        mov x0, x19
        bl 0x57aae58
        mov x0, sp
        bl {REQUEST_SAVE:#x}
        b restore
        no_metadata:
        mov w0, wzr
        restore:
        ldp x29, x30, [sp, #160]
        ldp x19, x20, [sp, #144]
        add sp, sp, #176
        ret
        field_blocked:
        mov w0, #3
        ret
        load_menu_blocked:
        mov w0, #4
        ret
        menu_blocked:
        mov w0, #5
        ret
        equipment_blocked:
        mov w0, #6
        ret
        blocked:
        mov w0, wzr
        ret
        check_party_window:
        tbnz w1, #31, window_closed
        stp x29, x30, [sp, #-16]!
        mov x0, x9
        bl 0x5974294
        cbz x0, window_done
        bl 0x59a11b8
        window_done:
        ldp x29, x30, [sp], #16
        ret
        window_closed:
        mov w0, wzr
        ret
        empty_name:
        .word 0
    ''', addr=SUBMIT)[0])
    result = bytes(asm.asm(f'b {GET_SAVE_RESULT:#x}', addr=RESULT)[0])
    if SUBMIT + len(submit) > RESULT:
        raise ValueError("Quick Save submission overlaps its result helper")
    return {SUBMIT: submit, RESULT: result}
