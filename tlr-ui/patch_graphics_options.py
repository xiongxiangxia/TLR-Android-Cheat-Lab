"""Install the frame-limit and legacy viewport scale settings in the added RX page."""

from keystone import Ks, KS_ARCH_ARM64, KS_MODE_LITTLE_ENDIAN

from patch_enemy_attack import CODE_PAGE


def patch(data):
    assembler = Ks(KS_ARCH_ARM64, KS_MODE_LITTLE_ENDIAN)
    start = CODE_PAGE + 0x200
    if any(data[start:start + 0x100]):
        raise ValueError('Graphics settings overlap existing native code')

    def put(address, source):
        code = bytes(assembler.asm(source, addr=address)[0])
        data[address:address + len(code)] = code
        return len(code)

    def hook(address, expected, source):
        if data[address:address + 4] != bytes.fromhex(expected):
            raise ValueError(f'Unexpected graphics instruction at {address:#x}')
        put(address, source)

    fps, render = start + 8, start + 0x50
    if put(fps, f'''
        stp x8, x9, [sp, #-16]!
        ldr w8, {start:#x}
        cbz w8, original
        fmov s2, w8
        b done
        original:
        fcsel s2, s0, s1, eq
        done:
        ldp x8, x9, [sp], #16
        b 0x542ba04
    ''') > render - fps:
        raise ValueError('Frame limiter code exceeds reservation')
    if put(render, f'''
        stp x8, x9, [sp, #-16]!
        ldr w8, {start + 4:#x}
        cbz w8, original
        fmov s0, w8
        ldp x8, x9, [sp], #16
        ret
        original:
        ldp x8, x9, [sp], #16
        b 0x4fc4254
    ''') > 0xb0:
        raise ValueError('Render scale code exceeds reservation')
    hook(0x542BA00, '020c211e', f'b {fps:#x}')
    hook(0x4EFCAB8, 'e71d0394', f'bl {render:#x}')
    return data
