"""Decode the Android party tables without changing game memory.

The unit IDs in each union are stable table indices, not pointers.  Keeping
all five slots (including holes) matters: compacting the list changes positions.
This module is an offline prototype; it is not yet connected to the APK.
"""
from dataclasses import dataclass
import struct


@dataclass(frozen=True)
class SavedUnion:
    index: int
    formation: int
    positions: tuple


def decode(unions: bytes, units: bytes) -> tuple:
    if len(unions) != 8 * 88 or len(units) != 404 * 528:
        raise ValueError("Unexpected party table size")
    result = []
    seen = set()
    for index in range(8):
        row = index * 88
        enabled = unions[row]
        if enabled not in (0, 1):
            raise ValueError("Unexpected union enabled flag")
        if not enabled:
            continue
        formation = struct.unpack_from('<h', unions, row + 10)[0]
        if not 0 <= formation < 346:
            raise ValueError("Invalid formation")
        positions = struct.unpack_from('<5h', unions, row + 14)
        if positions[0] < 0:
            raise ValueError("Enabled union has no leader")
        for unit in positions:
            if unit == -1:
                continue
            if not 0 <= unit < 404 or unit in seen:
                raise ValueError("Invalid or duplicated party member")
            seen.add(unit)
            if units[unit * 528 + 1] == 0:
                raise ValueError("Party member is not currently available")
            if units[unit * 528 + 8] != index:
                raise ValueError("Union and member tables disagree")
        result.append(SavedUnion(index, formation, positions))
    return tuple(result)
