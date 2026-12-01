import struct
import unittest
from party_preset_snapshot import decode


class SnapshotTest(unittest.TestCase):
    def setUp(self):
        self.unions = bytearray(8 * 88)
        self.units = bytearray(404 * 528)
        self.unions[0] = 1
        struct.pack_into('<h', self.unions, 10, 17)
        struct.pack_into('<5h', self.unions, 14, 7, -1, 8, -1, -1)
        for unit in (7, 8):
            self.units[unit * 528 + 1] = 1
            self.units[unit * 528 + 8] = 0

    def test_preserves_empty_slots(self):
        party = decode(self.unions, self.units)
        self.assertEqual(party[0].positions, (7, -1, 8, -1, -1))

    def test_rejects_inconsistent_membership(self):
        self.units[8 * 528 + 8] = 1
        with self.assertRaisesRegex(ValueError, 'disagree'):
            decode(self.unions, self.units)

    def test_rejects_departed_member(self):
        self.units[8 * 528 + 1] = 0
        with self.assertRaisesRegex(ValueError, 'not currently available'):
            decode(self.unions, self.units)

    def test_rejects_duplicate_member(self):
        struct.pack_into('<h', self.unions, 14 + 6, 7)
        with self.assertRaisesRegex(ValueError, 'duplicated'):
            decode(self.unions, self.units)

    def test_rejects_wrong_table_size(self):
        with self.assertRaisesRegex(ValueError, 'size'):
            decode(self.unions[:-1], self.units)


if __name__ == '__main__':
    unittest.main()
