"""Validate a saved party configuration before applying any game changes."""

from dataclasses import dataclass
from typing import FrozenSet, Optional, Tuple


@dataclass(frozen=True)
class UnionPreset:
    formation: int
    positions: Tuple[Optional[int], Optional[int], Optional[int], Optional[int], Optional[int]]


@dataclass(frozen=True)
class PartyLimits:
    max_unions: int
    max_units: int
    max_leaders: int
    available_members: FrozenSet[int]
    available_formations: FrozenSet[int]
    leaders: FrozenSet[int]


def validate(unions: Tuple[UnionPreset, ...], limits: PartyLimits) -> Tuple[str, ...]:
    """Return all detected reasons to reject the entire preset."""
    errors = []
    if not unions or len(unions) > limits.max_unions:
        errors.append("The current maximum number of unions would be exceeded.")
    seen = set()
    leader_count = 0
    for index, union in enumerate(unions, 1):
        if union.formation not in limits.available_formations:
            errors.append(f"Union {index}: formation {union.formation} is unavailable.")
        if len(union.positions) != 5:
            errors.append(f"Union {index}: invalid number of positions.")
            continue
        if union.positions[0] is None:
            errors.append(f"Union {index}: leader position is empty.")
        elif union.positions[0] not in limits.leaders:
            errors.append(f"Union {index}: leader is unavailable.")
        for member in union.positions:
            if member is None:
                continue
            if member not in limits.available_members:
                errors.append(f"Union {index}: member {member} is unavailable.")
            if member in seen:
                errors.append(f"Member {member} appears more than once.")
            seen.add(member)
            if member in limits.leaders:
                leader_count += 1
    if len(seen) > limits.max_units:
        errors.append("The current maximum number of units would be exceeded.")
    if leader_count > limits.max_leaders:
        errors.append("The current maximum number of leaders would be exceeded.")
    return tuple(errors)
