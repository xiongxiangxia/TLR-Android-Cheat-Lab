"""Checked decoders for the training selector's real PLAN battle records.

These do not read or write process memory. The action ID supplied by the
generated command table still needs to be validated in a live battle.
"""
from dataclasses import dataclass
from struct import unpack_from

ACTION_SIZE = 164
UNIT_SIZE = 528
ARTS_SIZE = 384
USABLE_SIZE = 1056
SPELL_SIZE = 192


@dataclass(frozen=True)
class CombatProgress:
    rank: int
    xp: int
    direction_xp: int
    growth_category: int
    art_slot: int


@dataclass(frozen=True)
class SpellProgress:
    kind: str
    rank: int
    xp: int
    growth_category: int
    art_slot: int


def combat_progress(action: bytes, unit: bytes, art_rows: bytes) -> CombatProgress:
    if len(action) != ACTION_SIZE or len(unit) != UNIT_SIZE or len(art_rows) % ARTS_SIZE:
        raise ValueError('invalid data record size')
    flags, = unpack_from('<Q', action, 108)
    if not flags & (1 << 45):
        raise ValueError('not a combat art')
    category, = unpack_from('<h', action, 44)
    slot, = unpack_from('<b', action, 46)
    if not (1 <= category <= 7 and 0 <= slot < 16):
        raise ValueError('invalid combat art category or slot')
    row, = unpack_from('<h', unit, 436 + (category - 1) * 2)
    if row < 0 or row >= len(art_rows) // ARTS_SIZE:
        raise ValueError('invalid character art row')
    offset = row * ARTS_SIZE + slot * 24
    xp, battle_xp = unpack_from('<ii', art_rows, offset)
    rank, = unpack_from('<b', art_rows, offset + 8)
    direction, pending_direction = unpack_from('<ii', art_rows, offset + 12)
    if not 1 <= rank <= 5:
        raise ValueError('invalid stored art level')
    return CombatProgress(rank, xp + battle_xp, direction + pending_direction, category, slot)


def exact_action_availability(usable: bytes, action_id: int):
    """Return True/False for an exact action, None if missing or ambiguous.

    An absent action is not proof the user disabled it: action variants may use
    different IDs. The live integration must resolve those cases conservatively.
    """
    if len(usable) != USABLE_SIZE or not 0 <= action_id <= 32767:
        raise ValueError('invalid usable-skill data')
    slots = [i for i in range(200) if unpack_from('<h', usable, i * 2)[0] == action_id]
    if len(slots) != 1:
        return None
    slot = slots[0]
    return bool(usable[400 + slot]) and not bool(usable[800 + slot])


def availability_by_skill_type(usable: bytes, action_id: int, actions: bytes):
    """Match the game's FindSameIdSkill: compare action skill_type, not row ID."""
    if len(usable) != USABLE_SIZE or len(actions) % ACTION_SIZE:
        raise ValueError('invalid skill data')
    count = len(actions) // ACTION_SIZE
    if action_id < 0 or action_id >= count:
        raise ValueError('invalid action ID')
    skill_type, = unpack_from('<H', actions, action_id * ACTION_SIZE + 18)
    for slot in range(200):
        known, = unpack_from('<h', usable, slot * 2)
        if known < 0:
            continue
        if known >= count:
            raise ValueError('invalid usable action ID')
        known_type, = unpack_from('<H', actions, known * ACTION_SIZE + 18)
        if known_type == skill_type:
            return bool(usable[400 + slot]) and not bool(usable[800 + slot])
    return None


def spell_progress(action: bytes, unit: bytes, spell_rows: bytes) -> SpellProgress:
    """Resolve mystic/item art progress using the game's category mapping."""
    if len(action) != ACTION_SIZE or len(unit) != UNIT_SIZE or len(spell_rows) % SPELL_SIZE:
        raise ValueError('invalid data record size')
    flags, = unpack_from('<Q', action, 108)
    category, = unpack_from('<h', action, 44)
    slot, = unpack_from('<b', action, 46)
    if flags & (1 << 46) and not flags & (1 << 47) and 14 <= category <= 20:
        kind, field = 'magic', 450 + (category - 14) * 2
    elif flags & (1 << 47) and not flags & (1 << 46) and 21 <= category <= 26:
        kind, field = 'item', 464 + (category - 21) * 2
    else:
        raise ValueError('unsupported spell category')
    row, = unpack_from('<h', unit, field)
    if not (0 <= row < len(spell_rows) // SPELL_SIZE and 0 <= slot < 16):
        raise ValueError('invalid character spell row or slot')
    offset = row * SPELL_SIZE + slot * 12
    xp, battle_xp = unpack_from('<ii', spell_rows, offset)
    rank, = unpack_from('<b', spell_rows, offset + 8)
    if not 1 <= rank <= 5:
        raise ValueError('invalid stored spell level')
    return SpellProgress(kind, rank, xp + battle_xp, category, slot)
