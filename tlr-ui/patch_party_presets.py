"""Apply party presets from the existing free-field game thread hook."""
import struct

from keystone import Ks, KS_ARCH_ARM64, KS_MODE_LITTLE_ENDIAN
from patch_inventory import CODE as INVENTORY, HOOK
from patch_teleport import MAP_POLL, COMMIT

BASE = 0x8890000
PAYLOAD = BASE + 0x800
REQUEST = PAYLOAD + 96
FRAME = REQUEST + 4


def patch(data):
    assembler = Ks(KS_ARCH_ARM64, KS_MODE_LITTLE_ENDIAN)

    def encode(address, source):
        return bytes(assembler.asm(source, addr=address)[0])

    if data[HOOK:HOOK + 4] != encode(HOOK, f'bl {INVENTORY:#x}'):
        raise ValueError('Party preset hook requires the inventory patch')
    if len(data) >= BASE:
        raise ValueError('Unexpected game library size')
    phoff, = struct.unpack_from('<Q', data, 32)
    size, count = struct.unpack_from('<HH', data, 54)
    if (size, count) != (56, 6):
        raise ValueError('Unexpected program header layout')
    headers = [bytes(data[phoff + i * size:phoff + (i + 1) * size]) for i in range(count)]
    if struct.unpack_from('<II', headers[3]) != (4, 4):
        raise ValueError('Expected the original build ID note header')
    rw = struct.unpack('<II6Q', headers[1])
    if rw[:2] != (1, 6) or rw[3] + rw[6] > BASE:
        raise ValueError('Party preset page would overlap game data')
    # The build ID remains in its section and in the first mapped segment.
    # Repurpose the redundant PT_NOTE entry without relocating the header table.
    headers[3] = struct.pack('<II6Q', 1, 5, BASE, BASE, BASE, 0x10000, 0x10000, 0x10000)
    headers[2], headers[3] = headers[3], headers[2]
    publish = encode(MAP_POLL, 'str w0, [x22, #0x118]')
    map_hook = data.find(publish, MAP_POLL, COMMIT)
    if map_hook < 0 or data.find(publish, map_hook + 4, COMMIT) >= 0:
        raise ValueError('Expected one world map state publication')
    map_entry = BASE + 0x600
    code = encode(BASE, f'''
        stp x0, x30, [sp, #-16]!
        ldr w8, [x19, #0x298]
        cmp w8, #2
        b.eq field_done
        ldr w0, [x20, #0x104]
        bl apply_request
        field_done:
        ldp x0, x30, [sp], #16
        b {INVENTORY:#x}
        apply_request:
        stp x29, x30, [sp, #-96]!
        stp x21, x22, [sp, #16]
        stp x23, x24, [sp, #32]
        stp x25, x26, [sp, #48]
        stp x27, x28, [sp, #64]
        str x19, [sp, #80]
        ldr w21, {REQUEST:#x}
        ldr w8, [x20, #0x188]
        cmp w21, w8
        b.eq finish
        cbz w0, reject
        ldr w8, [x20, #0x108]
        ldr w9, {FRAME:#x}
        sub w8, w8, w9
        cmp w8, #60
        b.hi reject
        adrp x8, #0x8501000
        ldr x8, [x8, #0xfb0]
        cbz x8, reject
        ldr x8, [x8]
        cbz x8, reject
        ldr x8, [x8, #0x28]
        cbz x8, reject
        ldr x8, [x8, #0x28]
        cbz x8, reject
        ldr x22, [x8, #0x3b70]
        ldr x23, [x8, #0x3d70]
        cbz x22, reject
        cbz x23, reject
        ldr w9, [x8, #0x1388]
        cmp w9, #72
        b.ne reject
        ldr w9, [x8, #0x138c]
        cmp w9, #346
        b.ne reject
        ldr x9, [x8, #0x13b0]
        cbz x9, reject
        str x9, [sp, #88]
        adrp x24, {BASE:#x}
        add x24, x24, #0x800
        mov w25, wzr
        mov w28, wzr
        mov w19, wzr
        validate_union:
        mov w8, #12
        madd x26, x25, x8, x24
        ldrsh w9, [x26]
        mov w8, #88
        madd x10, x25, x8, x22
        ldrb w11, [x10]
        cbnz w11, old_active
        cmn w9, #1
        b.eq old_valid
        mov w12, wzr
        empty_slot:
        add x13, x10, x12, lsl #1
        ldrsh w14, [x13, #14]
        cmn w14, #1
        b.ne reject
        add w12, w12, #1
        cmp w12, #5
        b.lo empty_slot
        b old_valid
        old_active:
        ldrb w11, [x10, #1]
        cbz w11, regular_union
        cmn w9, #1
        b.ne reject
        b next_union
        regular_union:
        mov w12, wzr
        old_member:
        add x13, x10, x12, lsl #1
        ldrsh w14, [x13, #14]
        cmn w14, #1
        b.eq old_next
        cmp w14, #404
        b.hs reject
        old_next:
        add w12, w12, #1
        cmp w12, #5
        b.lo old_member
        old_valid:
        cmn w9, #1
        b.eq next_union
        and w9, w9, #0x1ff
        cmp w9, #346
        b.hs reject
        ldrsh w10, [x26, #2]
        tbnz w10, #31, reject
        mov w27, w9
        mov w0, w9
        bl count_formation_unlock
        cmp w0, #1
        b.ge found_formation
        cbnz w27, reject
        # Like the stock menu, offer formation zero when the list is empty.
        mov w27, #1
        check_fallback:
        mov w0, w27
        bl count_formation_unlock
        cmp w0, #1
        b.ge reject
        add w27, w27, #1
        cmp w27, #346
        b.lo check_fallback
        found_formation:
        add w19, w19, #1
        mov w27, wzr
        validate_member:
        add x8, x26, x27, lsl #1
        ldrsh w9, [x8, #2]
        cmn w9, #1
        b.eq next_member
        cmp w9, #404
        b.hs reject
        mov w8, #528
        madd x8, x9, x8, x23
        ldrb w8, [x8, #1]
        cbz w8, reject
        add w28, w28, #1
        next_member:
        add w27, w27, #1
        cmp w27, #5
        b.lo validate_member
        next_union:
        add w25, w25, #1
        cmp w25, #8
        b.lo validate_union
        cbz w19, reject
        bl 0x5675800
        cmp w19, w0
        b.hi reject
        bl 0x5675848
        cmp w28, w0
        b.hi reject
        mov w25, wzr
        clear_union:
        mov w8, #88
        madd x8, x25, x8, x22
        ldrb w8, [x8]
        cbz w8, clear_next
        mov w8, #88
        madd x8, x25, x8, x22
        ldrb w8, [x8, #1]
        cbnz w8, clear_next
        mov w27, wzr
        clear_member:
        mov w0, w25
        mov w1, w27
        mov w2, #-1
        bl 0x5649f9c
        add w27, w27, #1
        cmp w27, #5
        b.lo clear_member
        mov w0, w25
        mov w1, wzr
        bl 0x564a28c
        clear_next:
        add w25, w25, #1
        cmp w25, #8
        b.lo clear_union
        mov w25, wzr
        mov w28, wzr
        apply_union:
        mov w8, #12
        madd x26, x25, x8, x24
        ldrsh w1, [x26]
        tbnz w1, #31, apply_next
        and w1, w1, #0x1ff
        mov w0, w25
        bl 0x564be60
        mov w0, w25
        ldrh w1, [x26]
        lsr w1, w1, #9
        bl 0x564c2a8
        add w28, w28, #1
        mov w27, wzr
        apply_member:
        add x8, x26, x27, lsl #1
        ldrsh w2, [x8, #2]
        tbnz w2, #31, apply_member_next
        mov w0, w25
        mov w1, w27
        bl 0x5649f9c
        apply_member_next:
        add w27, w27, #1
        cmp w27, #5
        b.lo apply_member
        apply_next:
        add w25, w25, #1
        cmp w25, #8
        b.lo apply_union
        mov w25, wzr
        guest_sort:
        mov w8, #88
        madd x8, x25, x8, x22
        ldrb w9, [x8]
        cbz w9, guest_next
        ldrb w9, [x8, #1]
        cbz w9, guest_next
        mov w0, w25
        mov w1, w19
        bl 0x564c2a8
        add w19, w19, #1
        guest_next:
        add w25, w25, #1
        cmp w25, #8
        b.lo guest_sort
        bl 0x564b270
        mov w9, #1
        b acknowledge
        reject:
        mov w9, #-1
        acknowledge:
        str w9, [x20, #0x18c]
        add x8, x20, #0x188
        stlr w21, [x8]
        finish:
        ldr x19, [sp, #80]
        ldp x27, x28, [sp, #64]
        ldp x25, x26, [sp, #48]
        ldp x23, x24, [sp, #32]
        ldp x21, x22, [sp, #16]
        ldp x29, x30, [sp], #96
        ret
        count_formation_unlock:
        ldr x8, [sp, #88]
        mov w9, #72
        madd x8, x0, x9, x8
        ldrb w9, [x8, #5]
        cmp w9, #1
        b.ne unavailable
        ldr w0, [x8, #8]
        tbnz w0, #31, unavailable
        b 0x561c72c
        unavailable:
        mov w0, wzr
        ret
    ''')
    map_code = encode(map_entry, f'''
        str w0, [x22, #0x118]
        cbz w0, done
        stp x20, x30, [sp, #-16]!
        str x0, [sp, #-16]!
        mov x20, x22
        bl {BASE + 0x20:#x}
        ldr x0, [sp], #16
        ldp x20, x30, [sp], #16
        done:
        ret
    ''')
    if BASE + len(code) > map_entry or map_entry + len(map_code) > PAYLOAD:
        raise ValueError('Party preset code exceeds its page')
    data[phoff:phoff + size * count] = b''.join(headers)
    data[HOOK:HOOK + 4] = encode(HOOK, f'bl {BASE:#x}')
    data[map_hook:map_hook + 4] = encode(map_hook, f'bl {map_entry:#x}')
    data.extend(bytes(BASE + 0x10000 - len(data)))
    data[BASE:BASE + len(code)] = code
    data[map_entry:map_entry + len(map_code)] = map_code
    return data
