"""Training command policy. Inputs must come from the game's generated commands.

This module is an offline reference implementation, not an Android hook.  In
particular, callers must not invent actions the game did not offer or override
its art-availability decisions.
"""
from dataclasses import dataclass
from typing import Optional, Sequence


@dataclass(frozen=True)
class Action:
    unit: int
    kind: str  # attack, revive, heal, support, or other
    enabled: bool = True
    rank: Optional[int] = None
    direction: Optional[int] = None
    direction_applicable: bool = False
    missing_highest_combat_art: bool = False
    lowest_combat_art: bool = False
    estimated_damage: Optional[float] = None
    attacker_strength: Optional[int] = None

    @property
    def needs_training(self):
        if self.missing_highest_combat_art and self.lowest_combat_art:
            return True
        if self.rank is None:
            return False
        if self.rank < 5:
            return True
        return (self.direction_applicable and self.direction is not None
                and abs(self.direction) < 577)


@dataclass(frozen=True)
class Command:
    index: int
    actions: Sequence[Action]
    available: bool = True
    # Relative expected damage; None means unknown, not zero.
    estimated_damage: Optional[float] = None


@dataclass(frozen=True)
class Situation:
    turn: int  # Human-facing turn number, starting at 1.
    total_knockouts: int  # Cumulative individual defeats in this battle.
    fallen_unions: int  # Currently down and revivable.
    living_unions: int
    allied_unions: int
    enemy_hp: Optional[float] = None
    damage_per_turn: Optional[float] = None  # Observed, not an assumed normal-attack value.


def emergency_enemy_attack(situation: Situation, user_multiplier: float) -> float:
    """Temporary battle-only protection; never raise a user's lower setting.

    The runtime adapter must separately preserve and restore the exact user
    setting. This function does not modify a setting or access game memory.
    """
    if (situation.total_knockouts >= 25 and situation.fallen_unions > 0
            and situation.living_unions <= 1):
        return min(user_multiplier, 0.1)
    return user_multiplier


def choose_command(commands: Sequence[Command], situation: Situation) -> Optional[int]:
    """Return an offered command index, or None if no safe candidate is known.

    The damage estimates are deliberately optional: an unknown normal attack
    is never assumed to deal positive damage (Mystic Seal can make it zero).
    """
    candidates = [c for c in commands if c.available and c.actions
                  and all(a.enabled for a in c.actions)]
    if not candidates:
        return None
    # A wipe is worse than the BR discount. Once the 25-KO threshold is reached,
    # revive fallen unions whenever possible; before it, tolerate some deaths.
    critical = (situation.fallen_unions > 0 and
                (situation.living_unions <= 1 or
                 situation.living_unions * 2 <= situation.allied_unions))
    # Avoid finishing with a union still KO'd: growth settlement can depend
    # on survival. This estimate cannot anticipate all enemy/ally actions.
    near_victory = (situation.enemy_hp is not None and situation.enemy_hp > 0
                    and situation.damage_per_turn is not None
                    and situation.damage_per_turn >= situation.enemy_hp)
    want_revive = situation.fallen_unions > 0 and (
        critical or situation.total_knockouts >= 25 or near_victory)
    turns_left = max(1, 30 - situation.turn)
    behind_schedule = (situation.enemy_hp is not None and situation.enemy_hp > 0
                       and situation.damage_per_turn is not None
                       and situation.damage_per_turn * turns_left < situation.enemy_hp)
    urgent = situation.turn >= 25 or behind_schedule

    def score(c):
        revives = [a for a in c.actions if a.kind == 'revive']
        attacks = [a for a in c.actions if a.kind == 'attack']
        training = sum(a.needs_training for a in c.actions)
        revive_training = sum(a.needs_training for a in revives)
        damage = c.estimated_damage
        if damage is None and attacks and all(a.estimated_damage is not None for a in attacks):
            damage = sum(a.estimated_damage for a in attacks)
        # A known zero is less useful than unknown damage during the final turns.
        finish = ((1 if damage is not None and damage > 0 else 0),
                  min(damage, situation.enemy_hp) if damage is not None and
                  situation.enemy_hp is not None else (damage or 0))
        strength = sum(a.attacker_strength or 0 for a in attacks)
        if want_revive:
            return (bool(revives), revive_training, training, finish, -len(attacks), -strength)
        if urgent:
            return (False, 0, finish, training, -len(attacks), -strength)
        # Avoid routine healing while trying to accumulate KO counts, and prefer
        # fewer/lower-strength attackers when there is no useful training.
        return (False, 0, training, -sum(a.kind in ('heal', 'revive') for a in c.actions),
                -len(attacks), -strength)

    return max(candidates, key=score).index
