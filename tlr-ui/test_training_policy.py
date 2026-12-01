import unittest
from training_policy import Action, Command, Situation, choose_command, emergency_enemy_attack


class TrainingPolicyTests(unittest.TestCase):
    def situation(self, **changes):
        values = dict(turn=3, total_knockouts=0, fallen_unions=0,
                      living_unions=5, allied_unions=5, enemy_hp=10000)
        values.update(changes)
        return Situation(**values)

    def test_unfinished_and_missing_highest_art_are_preferred(self):
        completed = Command(0, [Action(0, 'attack', rank=5, direction=577,
                                       direction_applicable=True)])
        unfinished = Command(1, [Action(1, 'attack', rank=4)])
        missing = Command(2, [Action(2, 'attack', rank=5,
                                     missing_highest_combat_art=True, lowest_combat_art=True)])
        self.assertEqual(choose_command([completed, unfinished], self.situation()), 1)
        self.assertEqual(choose_command([completed, missing], self.situation()), 2)

    def test_signed_direction_and_disabled_art(self):
        self.assertFalse(Action(1, 'attack', rank=5, direction=-577,
                                direction_applicable=True).needs_training)
        self.assertTrue(Action(1, 'attack', rank=5, direction=-576,
                               direction_applicable=True).needs_training)
        options = [Command(0, [Action(0, 'attack', rank=1, enabled=False)]),
                   Command(1, [Action(1, 'attack', rank=5)])]
        self.assertEqual(choose_command(options, self.situation()), 1)

    def test_revive_at_risk_or_after_25_individual_knockouts(self):
        options = [Command(0, [Action(0, 'attack', rank=1)]),
                   Command(1, [Action(1, 'revive', rank=1)]),
                   Command(2, [Action(2, 'revive', rank=5)])]
        self.assertEqual(choose_command(options, self.situation(fallen_unions=1)), 0)
        self.assertEqual(choose_command(options, self.situation(fallen_unions=1, total_knockouts=25)), 1)
        self.assertEqual(choose_command(options, self.situation(fallen_unions=1, living_unions=1)), 1)
        self.assertEqual(choose_command(options, self.situation(total_knockouts=25)), 0)
        self.assertEqual(choose_command(options, self.situation(fallen_unions=1, enemy_hp=300,
                                                                damage_per_turn=400)), 1)

    def test_late_turn_prefers_positive_damage_over_mystic_seal_zero(self):
        options = [Command(0, [Action(0, 'attack', rank=1)], estimated_damage=0),
                   Command(1, [Action(1, 'attack', rank=5)], estimated_damage=100)]
        self.assertEqual(choose_command(options, self.situation(turn=25)), 1)
        self.assertEqual(choose_command(options, self.situation(turn=10, damage_per_turn=0)), 1)
        self.assertEqual(choose_command(options, self.situation(turn=10, damage_per_turn=1000)), 0)

    def test_fewer_attackers_and_lower_strength_after_training(self):
        options = [Command(0, [Action(0, 'attack', rank=5, attacker_strength=50),
                               Action(1, 'attack', rank=5, attacker_strength=30)]),
                   Command(1, [Action(2, 'attack', rank=5, attacker_strength=40)]),
                   Command(2, [Action(3, 'attack', rank=5, attacker_strength=20)])]
        self.assertEqual(choose_command(options, self.situation()), 2)

    def test_no_safe_candidate(self):
        self.assertIsNone(choose_command([Command(0, [Action(0, 'attack')], available=False)],
                                         self.situation()))

    def test_emergency_damage_reduction_is_narrow_and_reversible(self):
        extreme = self.situation(total_knockouts=25, fallen_unions=1, living_unions=1)
        self.assertEqual(emergency_enemy_attack(extreme, 3.0), 0.1)
        self.assertEqual(emergency_enemy_attack(extreme, 0.05), 0.05)
        self.assertEqual(emergency_enemy_attack(self.situation(total_knockouts=24, fallen_unions=1,
                                                               living_unions=1), 3.0), 3.0)
        self.assertEqual(emergency_enemy_attack(self.situation(total_knockouts=25, fallen_unions=1,
                                                               living_unions=2), 3.0), 3.0)
        self.assertEqual(emergency_enemy_attack(self.situation(total_knockouts=25, living_unions=1), 3.0), 3.0)


if __name__ == '__main__':
    unittest.main()
