"""Emulate the emergency attack read using the v73 ARM64 library."""
import struct
import sys
import unittest
from zipfile import ZipFile

from unicorn import Uc, UC_ARCH_ARM64, UC_MODE_ARM
from unicorn.arm64_const import (UC_ARM64_REG_SP, UC_ARM64_REG_W0, UC_ARM64_REG_W9,
                                 UC_ARM64_REG_W10, UC_ARM64_REG_X8, UC_ARM64_REG_X20)

from patch_training_emergency import FLAG, HOOK, patch
from patch_enemy_attack import GETTERS


class EmergencyArm64Tests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        with ZipFile(cls.apk_path) as apk:
            data = bytearray(apk.read('lib/arm64-v8a/libUE4.so'))
        if data[HOOK:HOOK + 4] == bytes.fromhex('49fdff18'):
            patch(data)
        cls.data = data

    def machine(self, enabled=1, battle=1, knockouts=25, hp=(100, 0), multiplier=30, down=(),
                protect_finish=0):
        vm = Uc(UC_ARCH_ARM64, UC_MODE_ARM)
        for address, size in ((0x7dff000, 0x1000), (0x7e00000, 0x1000),
                              (0x8501000, 0x1000), (0x857d000, 0x1000),
                              (0x8884000, 0x1000),
                              (0x100000, 0x1000), (0x110000, 0x1000),
                              (0x120000, 0x5000), (0x130000, 0x3000)):
            vm.mem_map(address, size)
        vm.mem_write(0x7dff000, bytes(self.data[0x7dff000:0x7e00000]))
        put32 = lambda a, n: vm.mem_write(a, struct.pack('<I', n))
        put64 = lambda a, n: vm.mem_write(a, struct.pack('<Q', n))
        put32(0x7dff000, multiplier)
        put32(FLAG, enabled)
        put32(0x857dbe4, battle)
        put32(0x888421c, protect_finish)
        put64(0x8501fb0, 0x100000)
        put64(0x100000, 0x110000)
        put64(0x110028, 0x100000 + 0x100)
        put64(0x100128, 0x120000)
        put32(0x120000 + 315 * 64 + 8, 24)
        put32(0x120000 + 315 * 64 + 12, 1)
        put64(0x120000 + 315 * 64 + 48, 0x130000)
        vm.mem_write(0x130010, struct.pack('<H', knockouts))
        put32(0x120000 + 236 * 64 + 8, 700)
        put32(0x120000 + 236 * 64 + 12, 8)
        put64(0x120000 + 236 * 64 + 48, 0x131000)
        for i, current in enumerate(hp):
            vm.mem_write(0x131000 + i * 700, b'\x01')
            put32(0x131000 + i * 700 + 0x120, current)
            put32(0x131000 + i * 700 + 0x124, 100)
            if i in down:
                put32(0x131000 + i * 700 + 0x184, 1 << 2)
        return vm

    def result(self, **kwargs):
        vm = self.machine(**kwargs)
        vm.emu_start(HOOK, HOOK + 4, count=300)
        return vm.reg_read(UC_ARM64_REG_W9), struct.unpack('<I', vm.mem_read(0x7dff000, 4))[0]

    def test_survival_risk_reduces_damage_without_waiting_for_knockouts(self):
        self.assertEqual(self.result(), (1, 30))
        self.assertEqual(self.result(enabled=0), (30, 30))
        self.assertEqual(self.result(battle=0), (30, 30))
        self.assertEqual(self.result(knockouts=0), (1, 30))
        self.assertEqual(self.result(hp=(100, 100, 0)), (30, 30))
        self.assertEqual(self.result(hp=(100, 33, 0)), (1, 30))
        self.assertEqual(self.result(hp=(33, 33, 33)), (1, 30))
        self.assertEqual(self.result(hp=(34, 34, 34)), (30, 30))
        self.assertEqual(self.result(hp=(100, 100, 33)), (30, 30))
        self.assertEqual(self.result(hp=(100,)), (30, 30))
        self.assertEqual(self.result(multiplier=1), (1, 1))
        self.assertEqual(self.result(hp=(100, 100), down=(1,)), (1, 30))

    def test_finish_protection_only_affects_active_auto_training(self):
        self.assertEqual(self.result(hp=(100, 100), protect_finish=1), (1, 30))
        self.assertEqual(self.result(hp=(100, 100), protect_finish=1, enabled=0), (30, 30))
        self.assertEqual(self.result(hp=(100, 100), protect_finish=1, battle=0), (30, 30))

    def test_battle_end_clears_protection_and_pending_command(self):
        vm = self.machine(protect_finish=1)
        vm.mem_map(0x7dfe000, 0x1000)
        vm.mem_write(0x7dfe000, bytes(self.data[0x7dfe000:0x7dff000]))
        vm.mem_map(0x300000, 0x1000)
        vm.reg_write(UC_ARM64_REG_SP, 0x300800)
        vm.reg_write(UC_ARM64_REG_X8, 0x857d000)
        vm.mem_write(0x857dbf4, struct.pack('<I', 1))
        vm.mem_write(0x8884200, struct.pack('<Q', 0x1234))
        vm.emu_start(0x7dfef60, 0x7dfef64, count=30)
        self.assertEqual(bytes(vm.mem_read(0x857dbf4, 4)), bytes(4))
        self.assertEqual(bytes(vm.mem_read(0x888421c, 4)), bytes(4))
        self.assertEqual(bytes(vm.mem_read(0x8884200, 8)), bytes(8))
        self.assertEqual(bytes(vm.mem_read(0x7dff000, 4)), struct.pack('<I', 30))

    def test_real_damage_getters_and_other_targets(self):
        for index, phase in ((0, 12), (1, 12), (2, 8), (3, 12)):
            for source, target, damage, expected in ((40, 0, 100, 10),
                                                     (0, 40, 100, 100),
                                                     (40, 0, -50, -50),
                                                     (40, 0, 0, 0)):
                with self.subTest(getter=index, source=source, target=target, damage=damage):
                    vm = self.machine()
                    hook = GETTERS[index][0]
                    page = hook & ~0xfff
                    vm.mem_map(page, 0x1000)
                    vm.mem_write(page, bytes(self.data[page:page + 0x1000]))
                    vm.mem_map(0x200000, 0x1000)
                    vm.mem_write(0x200006, struct.pack('<bb', source, target))
                    offset = phase + (0, 8, 320, 336)[index]
                    vm.mem_write(0x200000 + offset, struct.pack('<i', damage))
                    vm.reg_write(UC_ARM64_REG_X8, 0x200000 if index == 0 else 0x200000 + phase)
                    vm.reg_write(UC_ARM64_REG_X20, 0x200000)
                    vm.reg_write(UC_ARM64_REG_W10, phase)
                    vm.emu_start(hook, hook + 4, count=400)
                    got = struct.unpack('<i', struct.pack('<I', vm.reg_read(UC_ARM64_REG_W0)))[0]
                    self.assertEqual(got, expected)

    def test_protection_releases_after_revive_and_never_overwrites_user_setting(self):
        vm = self.machine(multiplier=20)
        vm.emu_start(HOOK, HOOK + 4, count=300)
        self.assertEqual(vm.reg_read(UC_ARM64_REG_W9), 1)
        self.assertEqual(struct.unpack('<I', vm.mem_read(0x857dbf4, 4))[0], 1)
        vm.mem_write(0x131000 + 700 + 0x120, struct.pack('<I', 100))
        vm.emu_start(HOOK, HOOK + 4, count=300)
        self.assertEqual(vm.reg_read(UC_ARM64_REG_W9), 20)
        self.assertEqual(struct.unpack('<I', vm.mem_read(0x857dbf4, 4))[0], 0)
        vm.mem_write(0x857dbe4, struct.pack('<I', 0))
        vm.emu_start(HOOK, HOOK + 4, count=300)
        self.assertEqual(vm.reg_read(UC_ARM64_REG_W9), 20)
        self.assertEqual(struct.unpack('<I', vm.mem_read(0x7dff000, 4))[0], 20)


if __name__ == '__main__':
    EmergencyArm64Tests.apk_path = sys.argv.pop(1)
    unittest.main()
