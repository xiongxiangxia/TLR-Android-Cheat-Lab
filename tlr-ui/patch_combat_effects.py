"""Restore three equipment damage bonuses in Android 1.0.3."""

from keystone import Ks, KS_ARCH_ARM64, KS_MODE_LITTLE_ENDIAN


def patch(data):
    asm = Ks(KS_ARCH_ARM64, KS_MODE_LITTLE_ENDIAN)

    def encode(address, source):
        return bytes(asm.asm(source, addr=address)[0])

    def replace(address, expected, source):
        if data[address:address + 4] != bytes.fromhex(expected):
            raise ValueError(f'Unexpected combat effect instruction at {address:#x}')
        data[address:address + 4] = encode(address, source)

    # The ordinary-attack getter computes attack_teeth, then discards it.
    replace(0x55BD1E8, 'e0031f2a', 'nop')

    item_stub, unknown_stub, limit = 0x7DFF270, 0x7DFF2B0, 0x7DFF300
    if any(data[item_stub:limit]):
        raise ValueError('Combat effects overlap existing code')

    # Apply the same general Item Arts factor as the healing formula, then
    # apply the existing item-category factor in the offensive formula.
    item = encode(item_stub, '''
        stp x0, x2, [sp, #-32]!
        stp x3, x30, [sp, #16]
        bl 0x55989f8
        ldp x3, x30, [sp, #16]
        ldp x0, x2, [sp], #32
        b 0x5598cc8
    ''')
    if item_stub + len(item) > unknown_stub:
        raise ValueError('Item Arts trampoline exceeds its reservation')
    data[item_stub:item_stub + len(item)] = item
    replace(0x55ABF30, '66b3ff97', f'bl {item_stub:#x}')

    # Ragna-rock's impression is row 1168. Its Unknown bonus is stored in
    # the category fields even though 49 is a breed type. Supply those values
    # through the existing breed-type readers, which already check the target.
    unknown = encode(unknown_stub, '''
        cmp w0, #1168
        b.ne original
        cmp w1, #0xc1c
        b.eq breed
        cmp w1, #0xc1d
        b.ne original
        mov w0, #30
        ret
        breed:
        mov w0, #49
        ret
        original:
        stp x20, x19, [sp, #-32]!
        b 0x55f88bc
    ''')
    if unknown_stub + len(unknown) > limit:
        raise ValueError('Unknown bonus trampoline exceeds its reservation')
    data[unknown_stub:unknown_stub + len(unknown)] = unknown
    replace(0x55F88B8, 'f44fbea9', f'b {unknown_stub:#x}')
    return data
