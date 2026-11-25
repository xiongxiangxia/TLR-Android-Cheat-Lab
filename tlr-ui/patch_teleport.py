"""Add the experimental saved-position controls to Android 1.0.3."""

import struct

from keystone import Ks, KS_ARCH_ARM64, KS_MODE_LITTLE_ENDIAN

KICK_JUMP = 0x5768FD8
MAILBOX = 0x8883260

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
COMMIT = 0x7DFF850
TICK_HOOK = 0x574CC3C
COMMIT_HOOK = 0x574D47C


def patch(data):
    if any(data[ARRIVAL:COMMIT + 0x80]):
        raise ValueError('Teleport reservation overlaps native code')
    phoff, = struct.unpack_from('<Q', data, 32)
    phsize, phnum = struct.unpack_from('<HH', data, 54)
    for pos in range(phoff, phoff + phsize * phnum, phsize):
        entry = struct.unpack_from('<II6Q', data, pos)
        if entry[:4] == (1, 6, 0x7E0F000, 0x7E0F000):
            if entry[6] != 0xA74258 or entry[3] + entry[6] != MAILBOX - 8:
                raise ValueError('Unexpected game memory layout')
            struct.pack_into('<Q', data, pos + 40, entry[6] + 0x100)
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
    put(TICK, COMMIT, f'''
        stp x20, x30, [sp, #-16]!
        adrp x20, {MAILBOX & ~0xfff:#x}
        add x20, x20, #{MAILBOX & 0xfff:#x}
        ldr w8, [x20, #56]
        cbz w8, tick_flow
        cmp w8, #1
        b.eq capture
        cmp w8, #2
        b.eq begin_return
        stp wzr, wzr, [x20, #48]
        stp wzr, wzr, [x20, #56]
        stp wzr, wzr, [x20, #64]
        b finish

        begin_return:
        str wzr, [x20, #56]
        ldr w8, [x20, #68]
        cbz w8, finish
        mov w8, #1
        stp w8, w8, [x20, #48]
        str wzr, [x20, #64]
        str w8, [x20, #60]
        b tick_flow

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
        add x0, x8, #0x180
        bl 0x378e9bc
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
        str wzr, [x20, #56]
        b finish

        tick_flow:
        mov x0, x19
        mov x1, x20
        ldr w2, [x20, #64]
        bl {DISPATCH:#x}
        finish:
        ldr w8, [x19, #0x24c]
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
        b.ne done
        mov w9, #1
        str w9, [x8, #64]
        done:
        ldr x30, [sp], #16
        ret
    ''')
    redirect(TICK_HOOK, '684e42b9', TICK)
    redirect(COMMIT_HOOK, '707c0094', COMMIT)
    return data

