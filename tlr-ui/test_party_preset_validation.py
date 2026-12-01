import unittest

from party_preset_validation import PartyLimits, UnionPreset, validate


class PartyPresetValidationTest(unittest.TestCase):
    def setUp(self):
        self.limits = PartyLimits(2, 4, 2, frozenset({1, 2, 3, 4}),
                                  frozenset({10, 11}), frozenset({1, 3}))
        self.preset = (UnionPreset(10, (1, 2, None, None, None)),
                       UnionPreset(11, (3, 4, None, None, None)))

    def test_valid_party(self):
        self.assertEqual(validate(self.preset, self.limits), ())

    def test_missing_member_or_formation_rejects_whole_party(self):
        limits = PartyLimits(2, 4, 2, frozenset({1, 2, 3}), frozenset({10}), frozenset({1, 3}))
        errors = validate(self.preset, limits)
        self.assertTrue(any("member 4" in error for error in errors))
        self.assertTrue(any("formation 11" in error for error in errors))

    def test_duplicate_and_invalid_leader(self):
        bad = (UnionPreset(10, (2, 1, 1, None, None)),)
        errors = validate(bad, self.limits)
        self.assertTrue(any("leader" in error for error in errors))
        self.assertTrue(any("more than once" in error for error in errors))


if __name__ == "__main__":
    unittest.main()
