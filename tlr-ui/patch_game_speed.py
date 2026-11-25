"""Apply an independent multiplier to both game-clock update paths."""

import struct

from keystone import Ks, KS_ARCH_ARM64, KS_MODE_LITTLE_ENDIAN


SETTING = 0x7DFFF00
PATHS = (
    (0x7DFEF00, 0x542B880, 's1', 0x7DFFF04),
    (0x7DFEFFC, 0x542BBB4, 's2', 0x7DFFF10),
)


def patch(data):
    if any(data[SETTING:PATHS[-1][3] + 12]):
        raise ValueError('Game speed reservation overlaps existing code')
    asm = Ks(KS_ARCH_ARM64, KS_MODE_LITTLE_ENDIAN)

    def encode(address, instructions):
        return bytes(asm.asm(instructions, addr=address)[0])

    struct.pack_into('<f', data, SETTING, 1.0)
    for branch, resume, register, wrapper in PATHS:
        expected = encode(branch, f'b {resume:#x}')
        if data[branch:branch + 4] != expected:
            raise ValueError(f'Unexpected game-clock continuation at {branch:#x}')
        code = encode(wrapper, f'''
            ldr s31, {SETTING:#x}
            fmul {register}, {register}, s31
            b {resume:#x}
        ''')
        if len(code) != 12:
            raise ValueError('Unexpected size for game speed wrapper')
        data[wrapper:wrapper + len(code)] = code
        data[branch:branch + 4] = encode(branch, f'b {wrapper:#x}')
    return data
