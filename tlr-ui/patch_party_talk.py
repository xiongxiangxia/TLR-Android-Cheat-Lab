"""Filter only equipment requests and generic material reminders."""
from keystone import Ks, KS_ARCH_ARM64, KS_MODE_LITTLE_ENDIAN

from patch_party_presets import BASE

CODE = BASE + 0x900
MUTE = BASE + 0xA00
ALL_PLAYBACK = BASE + 0xB00
ALL_ACCESSORIES = BASE + 0xD00
ALL_WEAPONS = BASE + 0xF00
ALL_PRIORITY = BASE + 0x1100
RETURN_ACCESSORY = BASE + 0x1400
RETURN_WEAPONS = BASE + 0x1600
NEXT_DIALOGUE = 0x593142C
GET_DIALOGUE_ROW = 0x5726500
MUTED_CALLS = ((0x5644114, 0x5644200), (0x5644128, 0x56462A0),
               (0x564412C, 0x564608C), (0x5644130, 0x5644800))


def patch(data):
    asm = Ks(KS_ARCH_ARM64, KS_MODE_LITTLE_ENDIAN)

    def encode(address, source):
        return bytes(asm.asm(source, addr=address)[0])

    if len(data) < MUTE + 4 or any(data[CODE:MUTE + 4]):
        raise ValueError("Unexpected party talk code reservation")
    for index, (site, target) in enumerate(MUTED_CALLS):
        if data[site:site + 4] != encode(site, f'bl {target:#x}'):
            raise ValueError(f"Unexpected dialogue generation call at {site:#x}")
        stub = CODE + index * 20
        data[stub:stub + 20] = encode(stub, f'''
            ldr w16, {MUTE:#x}
            cmp w16, #1
            b.eq muted
            b {target:#x}
            muted:
            ret
        ''')
        data[site:site + 4] = encode(site, f'bl {stub:#x}')
    install_all_playback(data, encode)
    install_accessory_candidates(data, encode)
    install_weapon_candidates(data, encode)
    prioritize_other_dialogue(data, encode)
    return_old_accessory(data, encode)
    return_old_weapons(data, encode)
    return data


def return_old_weapons(data, encode):
    """Refund displaced weapon and shield keys after the stock handoff."""
    site = 0x564404C
    if data[site:site + 4] != encode(site, 'bl 0x5642f58'):
        raise ValueError("Unexpected equipment response dispatch")
    code = encode(RETURN_WEAPONS, '''
        stp x19, x20, [sp, #-64]!
        stp x21, x22, [sp, #16]
        stp x23, x30, [sp, #32]
        mov w19, w0
        mov w20, w1
        bl 0x5726500
        ldr w8, [x0, #8]
        lsr w8, w8, #16
        cmp w8, #232
        b.ne stock
        ldrsh w21, [x0]
        cmp w21, #404
        b.hs stock
        bl read_equipped
        stp w0, w1, [sp, #48]
        mov w0, w19
        mov w1, w20
        bl 0x5642f58
        mov w23, w0
        bl read_equipped
        mov w21, w0
        mov w22, w1
        ldr w0, [sp, #48]
        cmp w0, w21
        b.eq matched_main
        cmp w0, w22
        b.eq matched_sub
        bl refund
        b compare_second
        matched_main:
        mov w21, #-1
        b compare_second
        matched_sub:
        mov w22, #-1
        compare_second:
        ldr w0, [sp, #52]
        cmp w0, w21
        b.eq finish
        cmp w0, w22
        b.eq finish
        bl refund
        b finish
        stock:
        mov w0, w19
        mov w1, w20
        bl 0x5642f58
        mov w23, w0
        finish:
        mov w0, w23
        ldp x23, x30, [sp, #32]
        ldp x21, x22, [sp, #16]
        ldp x19, x20, [sp], #64
        ret

        refund:
        lsr w8, w0, #16
        cmp w8, #127
        b.ne no_refund
        mov w1, #1
        mov w2, wzr
        b 0x560d864
        no_refund:
        ret

        read_equipped:
        adrp x8, #0x8501000
        ldr x8, [x8, #0xfb0]
        ldr x8, [x8]
        ldr x8, [x8, #0x28]
        ldr x8, [x8, #0x28]
        ldr w9, [x8, #0x3d48]
        ldr x10, [x8, #0x3d70]
        madd x10, x21, x9, x10
        ldur w11, [x10, #0xa2]
        and w12, w11, #0xffff
        lsr w13, w11, #16
        ldr w9, [x8, #0x3c88]
        ldr w11, [x8, #0x3c8c]
        ldr x10, [x8, #0x3cb0]
        mov w0, #-1
        mov w1, #-1
        cmp w12, w11
        b.hs read_sub
        madd x8, x12, x9, x10
        ldr w0, [x8]
        read_sub:
        cmp w13, w11
        b.hs read_end
        madd x8, x13, x9, x10
        ldr w1, [x8]
        read_end:
        ret
    ''')
    if any(data[RETURN_WEAPONS:RETURN_WEAPONS + len(code)]):
        raise ValueError("Weapon return patch overlaps existing data")
    data[RETURN_WEAPONS:RETURN_WEAPONS + len(code)] = code
    data[site:site + 4] = encode(site, f'bl {RETURN_WEAPONS:#x}')


def return_old_accessory(data, encode):
    """Return the accessory displaced by a completed equipment request."""
    site = 0x5643110
    if data[site:site + 4] != encode(site, 'bl 0x5643448'):
        raise ValueError("Unexpected accessory handoff call")
    code = encode(RETURN_ACCESSORY, '''
        stp x19, x20, [sp, #-64]!
        stp x21, x22, [sp, #16]
        stp x23, x30, [sp, #32]
        mov w19, w0
        mov w20, w1
        mov w1, wzr
        bl 0x564d2b4
        mov w21, w0
        mov w0, w19
        mov w1, #1
        bl 0x564d2b4
        mov w22, w0
        mov w0, w19
        mov w1, w20
        bl 0x5643448
        mov w23, w0
        cmp w23, #1
        b.ne finish
        mov w0, w19
        mov w1, wzr
        bl 0x564d2b4
        str w0, [sp, #48]
        mov w0, w19
        mov w1, #1
        bl 0x564d2b4
        ldr w8, [sp, #48]
        cmp w8, w21
        b.eq consider_second
        mov w0, w21
        b add_accessory
        consider_second:
        cmp w0, w22
        b.eq finish
        mov w0, w22
        add_accessory:
        lsr w8, w0, #16
        cmp w8, #127
        b.ne finish
        mov w1, #1
        mov w2, wzr
        bl 0x560d864
        finish:
        mov w0, w23
        ldp x23, x30, [sp, #32]
        ldp x21, x22, [sp, #16]
        ldp x19, x20, [sp], #64
        ret
    ''')
    if any(data[RETURN_ACCESSORY:RETURN_ACCESSORY + len(code)]):
        raise ValueError("Accessory return patch overlaps existing data")
    data[RETURN_ACCESSORY:RETURN_ACCESSORY + len(code)] = code
    data[site:site + 4] = encode(site, f'bl {RETURN_ACCESSORY:#x}')


def prioritize_other_dialogue(data, encode):
    """Reserve dialogue slots for development advice before equipment in All."""
    advice = 0x56445F8
    redirects = (
        (0x5644114, CODE, 0),
        (0x5644118, advice, 32),
    )
    code = encode(ALL_PRIORITY, f'''
        ldr w16, {MUTE:#x}
        tbnz w16, #1, other_first
        b {CODE:#x}
        other_first:
        str x30, [sp, #-16]!
        bl {advice:#x}
        bl prioritize_skills
        ldr x30, [sp], #16
        b 0x5644200

        ldr w16, {MUTE:#x}
        tbnz w16, #1, already_generated
        b {advice:#x}
        already_generated:
        ret

        prioritize_skills:
        adrp x0, #0x8501000
        ldr x0, [x0, #0xfb0]
        ldr x0, [x0]
        ldr x0, [x0, #0x28]
        ldr x0, [x0, #0x28]
        mov w1, #0x4608
        add x1, x0, x1
        ldp w2, w3, [x1]
        cmp w2, #40
        b.ne sort_done
        cmp w3, #30
        b.ne sort_done
        ldr x2, [x0, #0x4630]
        cbz x2, sort_done
        add x3, x2, #1200
        mov x1, x2
        sort_scan:
        ldrsh w15, [x2]
        cmn w15, #1
        b.eq sort_done
        ldrb w15, [x2, #4]
        cmp w15, #4
        b.ne sort_next
        ldrb w15, [x2, #5]
        sub w15, w15, #1
        cmp w15, #1
        b.hi sort_next
        cmp x1, x2
        b.eq skill_sorted
        ldp x4, x5, [x2]
        ldp x6, x7, [x2, #16]
        ldr x8, [x2, #32]
        mov x9, x2
        shift_row:
        sub x15, x9, #40
        ldp x10, x11, [x15]
        ldp x12, x13, [x15, #16]
        ldr x14, [x15, #32]
        stp x10, x11, [x9]
        stp x12, x13, [x9, #16]
        str x14, [x9, #32]
        mov x9, x15
        cmp x9, x1
        b.hi shift_row
        stp x4, x5, [x1]
        stp x6, x7, [x1, #16]
        str x8, [x1, #32]
        skill_sorted:
        add x1, x1, #40
        sort_next:
        add x2, x2, #40
        cmp x2, x3
        b.lo sort_scan
        sort_done:
        ret
    ''')
    if any(data[ALL_PRIORITY:ALL_PRIORITY + len(code)]):
        raise ValueError("Party dialogue priority patch overlaps existing data")
    for site, original, offset in redirects:
        if data[site:site + 4] != encode(site, f'bl {original:#x}'):
            raise ValueError(f"Unexpected party dialogue priority call at {site:#x}")
        data[site:site + 4] = encode(site, f'bl {ALL_PRIORITY + offset:#x}')
    data[ALL_PRIORITY:ALL_PRIORITY + len(code)] = code


def install_accessory_candidates(data, encode):
    """Keep each eligible active unit instead of drawing one random winner."""
    hooks = (
        (0x5647714, '410c0054', 'duplicate_gate'),
        (0x56477EC, '1f050039', 'cooldown'),
        (0x564786C, '8a010054', 'lottery_gate'),
        (0x5647874, 'e711fe97', 'emit'),
    )
    for address, expected, _ in hooks:
        if data[address:address + 4] != bytes.fromhex(expected):
            raise ValueError(f"Unexpected accessory candidate instruction at {address:#x}")
    source = f'''
        duplicate_gate:
        ldr w16, {MUTE:#x}
        tbnz w16, #1, duplicate_continue
        b.eq duplicate_continue
        b 0x564789c
        duplicate_continue:
        b 0x5647718

        cooldown:
        ldr w16, {MUTE:#x}
        tbnz w16, #1, cooldown_continue
        strb wzr, [x8, #1]
        cooldown_continue:
        b 0x56477f0

        lottery_gate:
        ldr w16, {MUTE:#x}
        tbnz w16, #1, lottery_continue
        b.lt lottery_continue
        b 0x564789c
        lottery_continue:
        b 0x5647870

        emit:
        ldr w16, {MUTE:#x}
        tbnz w16, #1, all_emit
        b 0x55cc010
        all_emit:
        ldr x8, [x23]
        ldr x8, [x8, #0x28]
        ldr x8, [x8, #0x28]
        ldrsw x9, [x8, #0x3d48]
        ldr x10, [x8, #0x3d70]
        madd x10, x21, x9, x10
        ldrsb w10, [x10, #8]
        cmp w10, #8
        b.hs finish
        ldrsw x9, [x8, #0x3b48]
        ldr x8, [x8, #0x3b70]
        madd x8, x10, x9, x8
        ldrh w9, [x8]
        cmp w9, #1
        b.ne finish
        add x8, x8, #14
        mov w9, #5
        find_member:
        ldrsh w10, [x8], #2
        cmp w10, w21
        b.eq write_talk
        subs w9, w9, #1
        b.ne find_member
        b finish
        write_talk:
        str x30, [sp, #-16]!
        mov w1, #0xe70000
        orr w1, w1, w19
        mov w0, w21
        bl 0x5644eb4
        ldr x30, [sp], #16
        finish:
        b 0x564789c
    '''
    code = encode(ALL_ACCESSORIES, source)
    if any(data[ALL_ACCESSORIES:ALL_ACCESSORIES + len(code)]):
        raise ValueError("Accessory candidate patch overlaps existing data")
    data[ALL_ACCESSORIES:ALL_ACCESSORIES + len(code)] = code
    offsets = (0, 20, 36, 56)
    for (address, _, label), offset in zip(hooks, offsets):
        branch = "bl" if label == "emit" else "b"
        data[address:address + 4] = encode(address, f'{branch} {ALL_ACCESSORIES + offset:#x}')


def install_weapon_candidates(data, encode):
    """Emit the native weapon request for each eligible active unit."""
    hooks = (
        (0x564652C, 'b.ne 0x56466ec', 0),
        (0x5646644, 'strb wzr, [x8, #1]', 20),
        (0x56466C8, 'b.ge 0x56466ec', 36),
        (0x56466DC, 'bl 0x55ce170', 56),
    )
    for address, expected, _ in hooks:
        if data[address:address + 4] != encode(address, expected):
            raise ValueError(f"Unexpected weapon candidate instruction at {address:#x}")
    code = encode(ALL_WEAPONS, f'''
        ldr w16, {MUTE:#x}
        tbnz w16, #1, weapon_continue
        b.eq weapon_continue
        b 0x56466ec
        weapon_continue:
        b 0x5646530

        ldr w16, {MUTE:#x}
        tbnz w16, #1, keep_cooldown
        strb wzr, [x8, #1]
        keep_cooldown:
        b 0x5646648

        ldr w16, {MUTE:#x}
        tbnz w16, #1, accept_lottery
        b.lt accept_lottery
        b 0x56466ec
        accept_lottery:
        b 0x56466cc

        ldr w16, {MUTE:#x}
        tbnz w16, #1, all_weapon
        b 0x55ce170
        all_weapon:
        ldr x8, [x25]
        ldr x8, [x8, #0x28]
        ldr x8, [x8, #0x28]
        ldrsw x9, [x8, #0x3d48]
        ldr x10, [x8, #0x3d70]
        madd x10, x21, x9, x10
        ldrsb w10, [x10, #8]
        cmp w10, #8
        b.hs skip
        ldrsw x9, [x8, #0x3b48]
        ldr x8, [x8, #0x3b70]
        madd x8, x10, x9, x8
        ldrh w9, [x8]
        cmp w9, #1
        b.ne skip
        add x8, x8, #14
        mov w9, #5
        find_member:
        ldrsh w10, [x8], #2
        cmp w10, w21
        b.eq reserve
        subs w9, w9, #1
        b.ne find_member
        b skip
        reserve:
        stp x29, x30, [sp, #-48]!
        stp x0, x1, [sp, #16]
        stp x2, x3, [sp, #32]
        bl 0x55ccd98
        ldp x0, x1, [sp, #16]
        ldp x2, x3, [sp, #32]
        bl 0x55ce170
        cmp w0, #1
        b.ne restore
        bl 0x55cc8ec
        tbnz w0, #31, restore
        str w0, [sp, #16]
        bl 0x55ccbe0
        str w0, [sp, #20]
        ldr w0, [sp, #16]
        bl 0x55ccc10
        str w0, [sp, #24]
        mov w0, w19
        bl 0x5586288
        mov w1, w0
        mov w0, w21
        ldp w2, w3, [sp, #20]
        bl 0x5646764
        restore:
        ldp x29, x30, [sp], #48
        skip:
        mov w0, wzr
        ret
    ''')
    if any(data[ALL_WEAPONS:ALL_WEAPONS + len(code)]):
        raise ValueError("Weapon candidate patch overlaps existing data")
    data[ALL_WEAPONS:ALL_WEAPONS + len(code)] = code
    for address, original, offset in hooks:
        branch = "bl" if original.startswith("bl ") else "b"
        data[address:address + 4] = encode(address, f'{branch} {ALL_WEAPONS + offset:#x}')


def install_all_playback(data, encode):
    """Skip unavailable queued gear rows before the stock renderer opens them."""
    original = encode(NEXT_DIALOGUE, f'bl {GET_DIALOGUE_ROW:#x}')
    if data[NEXT_DIALOGUE:NEXT_DIALOGUE + 4] != original:
        raise ValueError("Unexpected party dialogue row lookup")
    code = encode(ALL_PLAYBACK, f'''
        ldr w16, {MUTE:#x}
        cmp w16, #2
        b.eq all_mode
        b {GET_DIALOGUE_ROW:#x}
        all_mode:
        stp x20, x21, [sp, #-32]!
        str x30, [sp, #16]
        mov w20, w0
        find_row:
        cmp w20, #30
        b.hs end_of_queue
        mov w0, w20
        bl {GET_DIALOGUE_ROW:#x}
        ldrb w8, [x0, #4]
        cmp w8, #2
        b.ne done
        mov x21, x0
        ldr w9, [x21, #8]
        lsr w10, w9, #16
        and w9, w9, #0xffff
        adrp x8, #0x8501000
        ldr x8, [x8, #0xfb0]
        ldr x8, [x8]
        ldr x8, [x8, #0x28]
        ldr x8, [x8, #0x28]
        cmp w10, #231
        b.eq accessory
        cmp w10, #232
        b.ne next_row
        add x8, x8, #0x3, lsl #12
        add x8, x8, #0xa00
        b inventory
        accessory:
        add x8, x8, #0x3, lsl #12
        add x8, x8, #0x9c0
        inventory:
        ldr w10, [x8, #12]
        cmp w9, w10
        b.hs next_row
        ldr w10, [x8, #8]
        ldr x8, [x8, #48]
        cbz x8, next_row
        madd x8, x9, x10, x8
        ldr w9, [x8]
        cmn w9, #1
        b.ne done
        next_row:
        add w20, w20, #1
        b find_row
        end_of_queue:
        adr x0, empty_row
        done:
        str w20, [x19, #0x248]
        ldr x30, [sp, #16]
        ldp x20, x21, [sp], #32
        ret
        empty_row:
        .word 0xffffffff
        .space 36
    ''')
    if any(data[ALL_PLAYBACK:ALL_PLAYBACK + len(code)]):
        raise ValueError("Party dialogue playback patch overlaps existing data")
    data[ALL_PLAYBACK:ALL_PLAYBACK + len(code)] = code
    data[NEXT_DIALOGUE:NEXT_DIALOGUE + 4] = encode(NEXT_DIALOGUE, f'bl {ALL_PLAYBACK:#x}')
