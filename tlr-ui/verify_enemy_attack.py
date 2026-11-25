"""Exercise the packaged enemy attack hooks with python -m pip install unicorn pyelftools."""

import argparse
from io import BytesIO
from pathlib import Path
import struct
from zipfile import ZipFile

from elftools.elf.elffile import ELFFile
from unicorn import Uc, UC_ARCH_ARM64, UC_MODE_ARM
from unicorn.arm64_const import (
    UC_ARM64_REG_SP, UC_ARM64_REG_W0, UC_ARM64_REG_W10, UC_ARM64_REG_X8,
    UC_ARM64_REG_X20,
)

from patch_enemy_attack import CODE_PAGE, GETTERS, LATCHED_ATTACK, PENDING_ATTACK
from patch_enemy_hp import HP_HOOK, IN_BATTLE, LATCHED, LIBRARY, PENDING, START_HOOK


def read_library(apk):
    with ZipFile(apk) as archive:
        return archive.read(LIBRARY)


def verify_elf(before, after):
    old = ELFFile(BytesIO(before))
    new = ELFFile(BytesIO(after))
    old_loads = [segment for segment in old.iter_segments() if segment['p_type'] == 'PT_LOAD']
    rx, rw = [segment for segment in new.iter_segments() if segment['p_type'] == 'PT_LOAD']
    assert rx['p_filesz'] == rx['p_memsz'] == CODE_PAGE + 0x1000
    assert rw['p_vaddr'] == old_loads[1]['p_vaddr']
    assert rw.data() == old_loads[1].data()
    for page in (0x1000, 0x4000, 0x10000):
        for segment in (rx, rw):
            assert segment['p_offset'] % page == segment['p_vaddr'] % page
        # The executable page and writable mapping must not share virtual pages.
        assert (rx['p_vaddr'] + rx['p_memsz'] + page - 1) // page <= rw['p_vaddr'] // page
    assert new.get_section_by_name('.dynamic').data() == old.get_section_by_name('.dynamic').data()
    assert new.get_section_by_name('.rela.dyn').data() == old.get_section_by_name('.rela.dyn').data()


def verify_hooks(library):
    vm = Uc(UC_ARCH_ARM64, UC_MODE_ARM)
    stack, row = 0x10000, 0x20000
    vm.mem_map(stack, 0x1000)
    vm.mem_map(row, 0x1000)
    vm.mem_map(LATCHED & ~0xfff, 0x1000)
    pages = {address & ~0xfff for address, _, _ in GETTERS}
    pages.update({START_HOOK & ~0xfff, HP_HOOK & ~0xfff, CODE_PAGE - 0x1000, CODE_PAGE})
    for page in sorted(pages):
        vm.mem_map(page, 0x1000)
        vm.mem_write(page, library[page:page + 0x1000])

    def put_int(address, value):
        vm.mem_write(address, struct.pack('<i', value))

    def get_int(address):
        return struct.unpack('<i', vm.mem_read(address, 4))[0]

    def start_battle():
        vm.reg_write(UC_ARM64_REG_SP, stack + 0x800)
        vm.emu_start(START_HOOK, START_HOOK + 4, count=40)

    put_int(PENDING, 30)
    put_int(PENDING_ATTACK, 23)
    start_battle()
    assert [get_int(address) for address in (LATCHED, IN_BATTLE, LATCHED_ATTACK)] == [30, 1, 23]
    put_int(PENDING_ATTACK, 50)
    assert get_int(LATCHED_ATTACK) == 23
    start_battle()
    assert get_int(LATCHED_ATTACK) == 50

    cases = 0
    # Both generations of the unit/union result are read by the same native getter.
    for getter_index, phase in ((0, 12), (0, 164), (1, 12), (1, 164), (2, 8), (3, 12)):
        hook = GETTERS[getter_index][0]
        x8 = row if getter_index == 0 else row + phase
        value = row + phase + (0, 8, 320, 336)[getter_index]
        for source, target in ((40, 0), (79, 39), (39, 0), (80, 0), (-1, 0), (40, -1), (40, 40)):
            vm.mem_write(row + 6, struct.pack('<bb', source, target))
            for multiplier in range(52):
                put_int(LATCHED_ATTACK, multiplier)
                for damage in (-100, 0, 1, 23, 100, 0x7ffffffe):
                    put_int(value, damage)
                    vm.reg_write(UC_ARM64_REG_X8, x8)
                    vm.reg_write(UC_ARM64_REG_X20, row)
                    vm.reg_write(UC_ARM64_REG_W10, phase)
                    vm.emu_start(hook, hook + 4, count=40)
                    got = struct.unpack('<i', struct.pack('<I', vm.reg_read(UC_ARM64_REG_W0)))[0]
                    scales = 40 <= source < 80 and 0 <= target < 40 and 1 <= multiplier <= 50
                    expected = (min(0x7ffffffe, max(1, damage * multiplier // 10))
                                if damage > 0 and scales else damage)
                    assert got == expected, (hook, source, target, multiplier, damage, got, expected)
                    cases += 1
    print(f'{cases} packaged ARM64 damage cases and battle-start latching passed.')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('previous_apk', type=Path)
    parser.add_argument('attack_apk', type=Path)
    args = parser.parse_args()
    before, after = map(read_library, (args.previous_apk, args.attack_apk))
    verify_elf(before, after)
    verify_hooks(after)
