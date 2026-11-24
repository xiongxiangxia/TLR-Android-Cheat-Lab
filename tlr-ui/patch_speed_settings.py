"""Use the menu settings for the two in-game high-speed modes."""

import struct

from keystone import Ks, KS_ARCH_ARM64, KS_MODE_LITTLE_ENDIAN


BATTLE_SETTING = 0x7DFEF70
FIELD_SETTING = 0x7DFEF74
LAST_ENGINE_RATE = 0x857DBE8
RX_LIMIT = 0x7DFF000


def patch(data):
    output = bytearray(data)
    code = Ks(KS_ARCH_ARM64, KS_MODE_LITTLE_ENDIAN)

    def replace(address, expected, assembly):
        assembled = bytes(code.asm(assembly, addr=address)[0])
        if len(assembled) != len(expected) or output[address:address + len(expected)] != expected:
            raise ValueError(f'Unexpected speed patch range at {address:#x}')
        output[address:address + len(assembled)] = assembled

    # The command menu still stores 600 when turbo is selected and 100 when
    # it is off. Substitute the chosen rate where either engine tick path
    # consumes that 6.0 marker, so the setting also works during playback.
    for hook, stub, register, expected in (
        (0x542B87C, 0x7DFEEE4, 's1', '010140bd'),
        (0x542BBB0, 0x7DFEFE0, 's2', '020140bd'),
    ):
        replace(hook, bytes.fromhex(expected), f'b {stub:#x}')
        replace(stub, bytes(32), f'''
            ldr {register}, [x8]
            fmov s31, #6.0
            fcmp {register}, s31
            ldr s31, {BATTLE_SETTING:#x}
            fcsel {register}, s31, {register}, eq
            adrp x8, {LAST_ENGINE_RATE & ~0xfff:#x}
            str {register}, [x8, #{LAST_ENGINE_RATE & 0xfff:#x}]
            b {hook + 4:#x}
        ''')

    # The original IsDash test sets the flags here. The normal coefficient
    # (2.0) is already in s13. Change it only on the dash path.
    field_hook = 0x57FB368
    field_stub = 0x7DFEF68
    replace(field_hook, bytes.fromhex('0190221e 2d1c2d1e'),
            f'b.eq {field_hook + 8:#x}; b {field_stub:#x}')
    replace(field_stub, bytes(8), f'ldr s13, {FIELD_SETTING:#x}; b {field_hook + 8:#x}')
    if any(output[BATTLE_SETTING:FIELD_SETTING + 4]):
        raise ValueError('Speed settings overlap an existing patch')
    struct.pack_into('<ff', output, BATTLE_SETTING, 2.0, 2.0)

    phoff, = struct.unpack_from('<Q', output, 32)
    size, count = struct.unpack_from('<HH', output, 54)
    loads = {}
    for i in range(count):
        pos = phoff + i * size
        header = struct.unpack_from('<II6Q', output, pos)
        if header[0] == 1:
            loads[header[1]] = pos, header
    rx, read_execute = loads[5]
    _, read_write = loads[6]
    if read_execute[5:7] != (0x7DFEFE0, 0x7DFEFE0) or read_write[2] != RX_LIMIT:
        raise ValueError('Unexpected boundary between the game library segments')
    if not read_write[3] + read_write[5] <= LAST_ENGINE_RATE < read_write[3] + read_write[6] - 3:
        raise ValueError('No writable slot for the observed battle rate')
    struct.pack_into('<QQ', output, rx + 32, RX_LIMIT, RX_LIMIT)
    return output
