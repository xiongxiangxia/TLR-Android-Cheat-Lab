import struct
import unittest
from training_command_decode import ROW_SIZE, decode


class CommandDecodeTests(unittest.TestCase):
    def row(self):
        data = bytearray(b'\xff' * ROW_SIZE)
        def put(offset, value):
            struct.pack_into('<i', data, offset, value)
        put(0, 4)
        base, slot = 384, 2
        put(base + 4, 9)
        put(base + 8 + slot * 4, 123)
        put(base + 28 + slot * 4, 17)
        for unit, action in [(0, 55), (4, 77)]:
            off = base + 88 + unit * 60 + slot * 4
            put(off, action)
            put(off + 20, 9)
            put(off + 40, unit + 10)
        return data

    def test_selected_target_command_and_unit_slots(self):
        command = decode(self.row(), 9, 123)
        self.assertEqual((command.union_id, command.command_slot, command.ap), (4, 2, 17))
        self.assertEqual([(a.unit_slot, a.action_id, a.target_id, a.ltu_id)
                          for a in command.actions], [(0, 55, 9, 10), (4, 77, 9, 14)])

    def test_reject_missing_and_ambiguous(self):
        row = self.row()
        with self.assertRaises(ValueError):
            decode(row, 9, 999)
        struct.pack_into('<i', row, 384 + 8, 123)
        with self.assertRaises(ValueError):
            decode(row, 9, 123)


if __name__ == '__main__':
    unittest.main()
