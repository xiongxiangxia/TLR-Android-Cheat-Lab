"""Add the experimental saved-position controls to Android 1.0.3."""

import struct

from keystone import Ks, KS_ARCH_ARM64, KS_MODE_LITTLE_ENDIAN

KICK_JUMP = 0x5768FD8
MAILBOX = 0x8884000

SET_POSITION = 0x575A534
CODE = 0x7DFF300

# x0 is URushField, x1 is a request with a 9-character UTF-16 buffer,
# six floats at +24, and a pending flag at +48. Runs from the game thread.
GUARD = f'''
    ldr w8, [x1, #48]
    cbz w8, done
    ldr w8, [x0, #0x1cc]
    cbnz w8, done
    ldr w8, [x0, #0x24c]
    cbnz w8, done
    ldr w8, [x0, #0x298]
    cbnz w8, done
    ldr w8, [x0, #0x2f0]
    cbnz w8, done
    ldrh w8, [x0, #0xb88]
    cbnz w8, done
    ldr w8, [x0, #0x220]
    cmp w8, #9
    b.ne done
    ldr x8, [x0, #0x218]
    cbz x8, done
    ldr x9, [x8]
    ldr x10, [x1]
    cmp x9, x10
    b.ne done
    ldr x9, [x8, #8]
    ldr x10, [x1, #8]
    cmp x9, x10
    b.ne done
    ldrh w9, [x8, #16]
    cbnz w9, done
    ldr x8, [x0, #0xb08]
    cbz x8, done
    ldr x8, [x8, #0x508]
    cbz x8, done
    ldr x8, [x8, #0x158]
    cbz x8, done
    str wzr, [x1, #48]
    ldp s0, s1, [x1, #24]
    ldp s2, s3, [x1, #32]
    ldp s4, s5, [x1, #40]
    b {SET_POSITION:#x}
    done:
    ret
'''

ARRIVAL = CODE
DISPATCH = ARRIVAL + 0x100

# Request +52 is the phase: 1 queued, 2 loading, 3 dispatched, 4 failed.
# w2 reports a matching map commit observed after this request was accepted.
FLOW = f'''
    ldr w8, [x1, #52]
    cmp w8, #1
    b.eq launch
    cmp w8, #2
    b.ne done
    cbz w2, done
    stp x19, x30, [sp, #-16]!
    mov x19, x1
    bl {ARRIVAL:#x}
    ldr w8, [x19, #48]
    cbnz w8, awaiting_pawn
    mov w8, #3
    str w8, [x19, #52]
    awaiting_pawn:
    ldp x19, x30, [sp], #16
    done:
    ret

    launch:
    ldr w8, [x0, #0x1cc]
    ldr w9, [x0, #0x24c]
    orr w8, w8, w9
    ldr w9, [x0, #0x298]
    orr w8, w8, w9
    ldr w9, [x0, #0x2f0]
    orr w8, w8, w9
    cbnz w8, done
    ldrh w8, [x0, #0xb88]
    cbnz w8, done
    ldr x8, [x0, #0xb08]
    cbz x8, done
    ldr x8, [x8, #0x508]
    cbz x8, done
    ldr x8, [x8, #0x158]
    cbz x8, done
    sub sp, sp, #48
    stp x19, x30, [sp, #32]
    mov x19, x1
    stp xzr, xzr, [sp]
    str x19, [sp, #16]
    mov w8, #9
    stp w8, w8, [sp, #24]
    add x1, sp, #16
    mov w2, #-1
    mov w3, #1
    mov w4, #1
    mov w5, #2
    mov w6, wzr
    mov w7, wzr
    fmov s0, wzr
    fmov s1, wzr
    fmov s2, wzr
    bl {KICK_JUMP:#x}
    mov w8, #2
    mov w9, #4
    cmp w0, #0
    csel w8, w8, w9, ne
    str w8, [x19, #52]
    ldp x19, x30, [sp, #32]
    add sp, sp, #48
    ret
'''

TICK = 0x7DFF600
MAP_POLL = 0x7DFF6E0
COMMIT = 0x7DFF850
COMMAND = 0x7DFF900
SLOT_TICK = 0x7DFF980
MOVEMENT = 0x7DFFD00
TICK_HOOK = 0x574CC3C
COMMIT_HOOK = 0x574D47C
MOVEMENT_HOOK = 0x57FB104
MAP_POLL_HOOK = 0x574DFE0
MAP_INPUT_HOOK = 0x579E2CC
MAP_INPUT = 0x7DFFD80
MAP_READY = 0x7DFFF20
RESTORE_PAYLOAD = 0x7DFFCC0
RESTORE_REQUEST = RESTORE_PAYLOAD + 48
RESTORE_STUB = 0x7DFFD9C


def patch(data):
    if any(data[ARRIVAL:MAP_INPUT + 0x80]) or any(data[MAP_READY:0x7E00000]):
        raise ValueError('Teleport reservation overlaps native code')
    phoff, = struct.unpack_from('<Q', data, 32)
    phsize, phnum = struct.unpack_from('<HH', data, 54)
    for pos in range(phoff, phoff + phsize * phnum, phsize):
        entry = struct.unpack_from('<II6Q', data, pos)
        if entry[:4] == (1, 6, 0x7E0F000, 0x7E0F000):
            if entry[6] != 0xA74258 or entry[3] + entry[6] != 0x8883258:
                raise ValueError('Unexpected game memory layout')
            struct.pack_into('<Q', data, pos + 40, MAILBOX + 0x220 - entry[3])
            break
    else:
        raise ValueError('Missing writable game segment')
    asm = Ks(KS_ARCH_ARM64, KS_MODE_LITTLE_ENDIAN)

    def put(address, limit, source):
        code = bytes(asm.asm(source, addr=address)[0])
        if address + len(code) > limit:
            raise ValueError('Teleport code exceeds its reservation')
        data[address:address + len(code)] = code

    def redirect(address, expected, target):
        if data[address:address + 4].hex() != expected:
            raise ValueError(f'Unexpected field hook at {address:#x}')
        put(address, address + 4, f'bl {target:#x}')

    put(ARRIVAL, DISPATCH, GUARD)
    put(DISPATCH, TICK, FLOW)
    put(0x7dff500, TICK, f'''
        stp x0, x1, [sp, #-64]!
        stp x2, x8, [sp, #16]
        stp x9, x30, [sp, #32]
        adrp x9, #0x857d000
        ldr w8, [x9, #0xbf0]
        cbnz w8, ready
        adrp x0, {MAILBOX:#x}
        mov x1, #0x1000
        mov x2, #3
        mov x8, #226
        svc #0
        cbnz x0, failed
        adrp x9, #0x857d000
        mov w8, #1
        str w8, [x9, #0xbf0]
        ready:
        ldp x9, x30, [sp, #32]
        ldp x2, x8, [sp, #16]
        ldp x0, x1, [sp], #64
        b {TICK:#x}
        failed:
        ldp x9, x30, [sp, #32]
        ldp x2, x8, [sp, #16]
        ldp x0, x1, [sp], #64
        ldr w8, [x19, #0x24c]
        ret
    ''')
    put(TICK, MAP_POLL, f'''
        stp x20, x30, [sp, #-16]!
        adrp x20, {MAILBOX & ~0xfff:#x}
        add x20, x20, #{MAILBOX & 0xfff:#x}
        ldr w9, [x19, #0x298]
        cmp w9, #2
        b.eq read_movement
        str wzr, [x20, #0x118]
        str xzr, [x20, #0x120]
        read_movement:
        ldr w8, [x20, #0x100]
        str wzr, [x20, #0x100]
        cbz w8, publish_state
        ldr w9, [x19, #0x1cc]
        ldr w10, [x19, #0x24c]
        orr w9, w9, w10
        ldr w10, [x19, #0x298]
        orr w9, w9, w10
        ldr w10, [x19, #0x2f0]
        orr w9, w9, w10
        ldrh w10, [x19, #0xb88]
        orr w9, w9, w10
        ldrb w10, [x19, #0xb4a]
        orr w9, w9, w10
        adrp x10, #0x857d000
        ldr w10, [x10, #0xbe4]
        orr w9, w9, w10
        cbnz w9, blocked
        adrp x10, #0x853a000
        ldr x10, [x10, #0x480]
        cbz x10, blocked
        ldr x10, [x10]
        cbz x10, blocked
        ldr x10, [x10, #0x48]
        cbz x10, publish_state
        ldr w9, [x10, #0x23c]
        cmn w9, #2
        b.ne publish_state
        blocked:
        mov w8, wzr
        publish_state:
        str w8, [x20, #0x104]
        ldr w9, [x20, #0x108]
        add w9, w9, #1
        str w9, [x20, #0x108]
        ldr w12, {COMMAND:#x}
        bl {SLOT_TICK:#x}
        add x20, x20, #0x80
        ldr w12, {COMMAND + 4:#x}
        bl {SLOT_TICK:#x}
        ldr w8, [x19, #0x24c]
        ldp x20, x30, [sp], #16
        ret
    ''')
    put(SLOT_TICK, MOVEMENT, f'''
        stp x20, x30, [sp, #-16]!
        ldr w8, [x20, #56]
        cmp w8, w12
        b.eq tick_flow
        and w8, w12, #3
        cmp w8, #1
        b.eq capture
        cmp w8, #2
        b.eq begin_return
        stp wzr, wzr, [x20, #48]
        str w12, [x20, #56]
        str wzr, [x20, #60]
        stp wzr, wzr, [x20, #64]
        b finish

        begin_return:
        ldr w8, [x20, #68]
        cbz w8, reject_return
        # The native map poll owns this request while a picker is open.
        ldr w8, [x19, #0x298]
        cmp w8, #2
        b.eq finish
        adrp x8, {MAILBOX & ~0xfff:#x}
        add x8, x8, #{MAILBOX & 0xfff:#x}
        ldr w9, [x8, #0x104]
        cbz w9, reject_return
        eor x9, x20, #0x80
        # The two slots are 0x60 and 0xe0 within this aligned block.
        ldr w9, [x9, #52]
        sub w9, w9, #1
        cmp w9, #1
        b.ls reject_return
        ldr w8, [x19, #0x1cc]
        ldr w9, [x19, #0x24c]
        orr w8, w8, w9
        ldr w9, [x19, #0x298]
        orr w8, w8, w9
        ldr w9, [x19, #0x2f0]
        orr w8, w8, w9
        cbnz w8, reject_return
        mov w8, #1
        stp w8, w8, [x20, #48]
        str wzr, [x20, #64]
        str w8, [x20, #60]
        str w12, [x20, #56]
        b tick_flow
        reject_return:
        mov w8, #4
        str w8, [x20, #52]
        str w12, [x20, #56]
        b finish

        capture:
        stp wzr, wzr, [x20, #48]
        str wzr, [x20, #68]
        ldr w8, [x19, #0x1cc]
        ldr w9, [x19, #0x24c]
        orr w8, w8, w9
        ldr w9, [x19, #0x298]
        orr w8, w8, w9
        ldr w9, [x19, #0x2f0]
        orr w8, w8, w9
        cbnz w8, capture_failed
        ldrh w8, [x19, #0xb88]
        cbnz w8, capture_failed
        ldr w8, [x19, #0x220]
        cmp w8, #9
        b.ne capture_failed
        ldr x8, [x19, #0x218]
        cbz x8, capture_failed
        ldp x9, x10, [x8]
        stp x9, x10, [x20]
        strh wzr, [x20, #16]
        ldr x8, [x19, #0xb08]
        cbz x8, capture_failed
        ldr x8, [x8, #0x508]
        cbz x8, capture_failed
        ldr x8, [x8, #0x158]
        cbz x8, capture_failed
        ldr w9, [x8, #0x190]
        ldr w10, [x8, #0x194]
        ldr w11, [x8, #0x198]
        stp w9, w10, [x20, #24]
        str w11, [x20, #32]
        stp x12, xzr, [sp, #-16]!
        add x0, x8, #0x180
        bl 0x378e9bc
        ldp x12, xzr, [sp], #16
        stp s0, s1, [x20, #36]
        str s2, [x20, #44]
        mov w8, #1
        str w8, [x20, #68]
        mov w8, #5
        b capture_end
        capture_failed:
        mov w8, #6
        capture_end:
        str w8, [x20, #60]
        str w12, [x20, #56]
        b finish

        tick_flow:
        ldr w8, [x20, #52]
        sub w9, w8, #1
        cmp w9, #1
        b.hi finish
        adrp x8, {MAILBOX & ~0xfff:#x}
        add x8, x8, #{MAILBOX & 0xfff:#x}
        ldr w8, [x8, #0x104]
        cbnz w8, dispatch
        ldr w8, [x20, #52]
        cmp w8, #1
        b.ne finish
        mov w8, #4
        str w8, [x20, #52]
        b finish
        dispatch:
        mov x0, x19
        mov x1, x20
        ldr w2, [x20, #64]
        bl {DISPATCH:#x}
        finish:
        ldp x20, x30, [sp], #16
        ret
    ''')
    put(COMMIT, COMMIT + 0x80, f'''
        str x30, [sp, #-16]!
        bl 0x576c63c
        adrp x8, {MAILBOX & ~0xfff:#x}
        add x8, x8, #{MAILBOX & 0xfff:#x}
        ldr w9, [x8, #52]
        cmp w9, #2
        b.ne second
        mov w9, #1
        str w9, [x8, #64]
        second:
        ldr w9, [x8, #0xb4]
        cmp w9, #2
        b.ne done
        mov w9, #1
        str w9, [x8, #0xc0]
        done:
        ldr x30, [sp], #16
        ret
    ''')
    put(MOVEMENT, MOVEMENT + 0x80, f'''
        adrp x8, {MAILBOX & ~0xfff:#x}
        add x8, x8, #{MAILBOX & 0xfff:#x}
        mov w9, #1
        str w9, [x8, #0x100]
        mov x0, x19
        ret
    ''')
    # Game-thread pulse after the world/city picker passes its own input checks.
    put(MAP_INPUT, MAP_INPUT + 0x80, f'''
        adrp x8, {MAILBOX & ~0xfff:#x}
        add x8, x8, #{MAILBOX & 0xfff:#x}
        ldr w9, [x8, #0x108]
        str w9, [x8, #0x128]
        str x19, [x8, #0x120]
        ldrb w8, [x19, #0x9d]
        ret
    ''')
    # Called with the field, active picker and shared state in x19/x21/x22.
    put(MAP_READY, 0x7E00000, f'''
        cbz x21, blocked
        ldr x8, [x22, #0x120]
        cmp x8, x21
        b.ne blocked
        ldr w8, [x22, #0x108]
        ldr w9, [x22, #0x128]
        sub w8, w8, w9
        cmp w8, #1
        b.hi blocked
        ldrb w8, [x21, #0x120]
        cmp w8, #6
        b.ne blocked
        ldrb w8, [x21, #0x7c]
        ldrh w9, [x21, #0x9e]
        orr w8, w8, w9
        ldr w9, [x19, #0x1cc]
        orr w8, w8, w9
        ldr w9, [x19, #0x24c]
        orr w8, w8, w9
        ldr w9, [x19, #0x2f0]
        orr w8, w8, w9
        ldrh w9, [x19, #0xb88]
        orr w8, w8, w9
        adrp x9, #0x857d000
        ldr w9, [x9, #0xbe4]
        orr w8, w8, w9
        cbnz w8, blocked
        ldr x8, [x19, #0xb08]
        cbz x8, blocked
        ldr x8, [x8, #0x508]
        cbz x8, blocked
        adrp x9, #0x853a000
        ldr x9, [x9, #0x480]
        cbz x9, blocked
        ldr x9, [x9]
        cbz x9, blocked
        ldr x9, [x9, #0x48]
        cbz x9, ready
        ldr w9, [x9, #0x23c]
        cmn w9, #2
        b.eq blocked
        ready:
        mov w0, #1
        ret
        blocked:
        mov w0, wzr
        ret
    ''')
    # Preserve a real menu selection. For a passive poll, supply a normal
    # FMapResultData, including an owned FString for the original caller.
    put(MAP_POLL, COMMIT, f'''
        stp x20, x21, [sp, #-48]!
        stp x22, x23, [sp, #16]
        stp x24, x30, [sp, #32]
        mov x20, x8
        ldp x21, x9, [x0, #0x30]
        cmp x21, #0
        csel x21, x21, x9, ne
        bl 0x57a6024
        adrp x22, {MAILBOX & ~0xfff:#x}
        add x22, x22, #{MAILBOX & 0xfff:#x}
        mov w0, wzr
        ldrb w8, [x20]
        cbnz w8, publish
        bl {MAP_READY:#x}
        publish:
        str w0, [x22, #0x118]
        mov x23, x22
        ldr w24, {COMMAND:#x}
        bl command
        add x23, x22, #0x80
        ldr w24, {COMMAND + 4:#x}
        bl command
        ldp x24, x30, [sp, #32]
        ldp x22, x23, [sp, #16]
        ldp x20, x21, [sp], #48
        ret

        command:
        ldr w8, [x23, #56]
        cmp w8, w24
        b.eq done
        and w8, w24, #3
        cmp w8, #2
        b.ne done
        ldr w8, [x23, #68]
        cbz w8, reject
        ldr w8, [x22, #0x118]
        cbz w8, reject
        ldr w8, [x23, #52]
        cmp w8, #2
        b.eq done
        eor x8, x23, #0x80
        ldr w8, [x8, #52]
        sub w8, w8, #1
        cmp w8, #1
        b.ls reject
        str x30, [sp, #-16]!
        mov w0, #18
        mov w1, wzr
        bl 0x36c8958
        ldr x30, [sp], #16
        cbz x0, reject
        ldr q0, [x23]
        str q0, [x0]
        strh wzr, [x0, #16]
        str x0, [x20, #8]
        mov w8, #9
        stp w8, w8, [x20, #16]
        mov w8, #-1
        mov w9, #1
        stp w8, w9, [x20, #40]
        mov w8, #2
        str w8, [x20, #48]
        strb w9, [x20]
        stp w9, w8, [x23, #48]
        str wzr, [x23, #64]
        str w24, [x23, #56]
        str wzr, [x22, #0x118]
        ret
        reject:
        mov w8, #4
        str w8, [x23, #52]
        str w24, [x23, #56]
        done:
        ret
    ''')
    redirect(TICK_HOOK, '684e42b9', 0x7dff500)
    # Java stages saved positions in the existing settings page. Only the
    # game thread writes to the field data page.
    if (any(data[RESTORE_PAYLOAD:RESTORE_REQUEST + 4])
            or any(data[RESTORE_STUB:0x7DFFDE8])):
        raise ValueError('Saved position restore overlaps native code')
    put(RESTORE_STUB, 0x7DFFDE8, f'''
        adrp x9, #{RESTORE_PAYLOAD & ~0xfff:#x}
        add x9, x9, #{RESTORE_PAYLOAD & 0xfff:#x}
        ldr w10, [x9, #48]
        ldr w11, [x20, #0x218]
        cmp w10, w11
        b.eq done_restore
        and x11, x10, #1
        add x11, x20, x11, lsl #7
        ldp x12, x13, [x9]
        stp x12, x13, [x11]
        ldp x12, x13, [x9, #16]
        stp x12, x13, [x11, #16]
        ldp x12, x13, [x9, #32]
        stp x12, x13, [x11, #32]
        mov w12, #1
        str w12, [x11, #68]
        str w10, [x20, #0x218]
        done_restore:
        ldr w8, [x20, #0x100]
        b #0x7dff624
    ''')
    if data[0x7DFF620:0x7DFF624] != bytes(asm.asm('ldr w8, [x20, #0x100]')[0]):
        raise ValueError('Unexpected field restore hook')
    put(0x7DFF620, 0x7DFF624, f'b #{RESTORE_STUB:#x}')
    redirect(COMMIT_HOOK, '707c0094', COMMIT)
    # PlayerMove reaches this instruction after both native movement checks pass.
    redirect(MOVEMENT_HOOK, 'e00313aa', MOVEMENT)
    redirect(MAP_INPUT_HOOK, '68764239', MAP_INPUT)
    redirect(MAP_POLL_HOOK, '11600194', MAP_POLL)
    return data

