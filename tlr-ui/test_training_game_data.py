import struct
import unittest
from training_game_data import (ACTION_SIZE, ARTS_SIZE, UNIT_SIZE, USABLE_SIZE,
                                combat_progress, exact_action_availability, spell_progress,
                                availability_by_skill_type)


class GameDataTests(unittest.TestCase):
    def test_saved_and_battle_progress_for_correct_category_and_slot(self):
        action, unit, rows = bytearray(ACTION_SIZE), bytearray(UNIT_SIZE), bytearray(ARTS_SIZE * 2)
        struct.pack_into('<Q', action, 108, 1 << 45)
        struct.pack_into('<h', action, 44, 3)
        struct.pack_into('<b', action, 46, 7)
        struct.pack_into('<h', unit, 436 + 4, 1)
        off = ARTS_SIZE + 7 * 24
        struct.pack_into('<ii', rows, off, 100, 20)
        struct.pack_into('<b', rows, off + 8, 4)
        struct.pack_into('<ii', rows, off + 12, -250, -12)
        value = combat_progress(action, unit, rows)
        self.assertEqual((value.rank, value.xp, value.direction_xp), (4, 120, -262))
        self.assertEqual((value.growth_category, value.art_slot), (3, 7))

    def test_invalid_art_rejected(self):
        with self.assertRaises(ValueError):
            combat_progress(bytes(ACTION_SIZE), bytes(UNIT_SIZE), bytes(ARTS_SIZE))

    def test_exact_availability_and_ambiguity(self):
        row = bytearray(b'\xff' * 400 + b'\x00' * (USABLE_SIZE - 400))
        struct.pack_into('<h', row, 14, 42)
        row[407] = 1
        self.assertTrue(exact_action_availability(row, 42))
        row[807] = 1
        self.assertFalse(exact_action_availability(row, 42))
        self.assertIsNone(exact_action_availability(row, 43))
        struct.pack_into('<h', row, 16, 42)
        self.assertIsNone(exact_action_availability(row, 42))

    def test_magic_and_item_use_their_own_category_row(self):
        action, unit, rows = bytearray(ACTION_SIZE), bytearray(UNIT_SIZE), bytearray(192 * 2)
        struct.pack_into('<h', action, 44, 17)
        struct.pack_into('<b', action, 46, 2)
        struct.pack_into('<Q', action, 108, 1 << 46)
        struct.pack_into('<h', unit, 450 + 3 * 2, 1)
        struct.pack_into('<ii', rows, 192 + 2 * 12, 90, 30)
        struct.pack_into('<b', rows, 192 + 2 * 12 + 8, 3)
        spell = spell_progress(action, unit, rows)
        self.assertEqual((spell.kind, spell.rank, spell.xp), ('magic', 3, 120))
        struct.pack_into('<Q', action, 108, 1 << 47)
        struct.pack_into('<h', action, 44, 26)
        struct.pack_into('<h', unit, 464 + 5 * 2, 1)
        self.assertEqual(spell_progress(action, unit, rows).kind, 'item')

    def test_skill_type_resolves_variants_and_honours_disabled(self):
        usable = bytearray(b'\xff' * 400 + b'\x00' * (USABLE_SIZE - 400))
        actions = bytearray(ACTION_SIZE * 4)
        struct.pack_into('<h', usable, 6, 1)
        struct.pack_into('<H', actions, ACTION_SIZE + 18, 321)
        struct.pack_into('<H', actions, 2 * ACTION_SIZE + 18, 321)
        usable[403] = 1
        self.assertTrue(availability_by_skill_type(usable, 2, actions))
        usable[803] = 1
        self.assertFalse(availability_by_skill_type(usable, 2, actions))
        self.assertIsNone(availability_by_skill_type(usable, 3, actions))


if __name__ == '__main__':
    unittest.main()
