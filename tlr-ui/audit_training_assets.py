"""Audit combat-art selector assumptions against an extracted PLAN asset."""
import collections
from pathlib import Path
import struct
import sys

sys.path.insert(0, str(Path(__file__).resolve().parents[2]))
from read_tlr_battle_tables import load_sheets

table = load_sheets(Path(sys.argv[1]))['battle_action_data']
width, labels, _, rows = table
counts, combat_valid, exceptions = collections.Counter(), 0, []
for index, name in enumerate(labels):
    off = index * width
    flags, = struct.unpack_from('<Q', rows, off + 108)
    kinds = [name for bit, name in ((45, 'combat'), (46, 'magic'), (47, 'item'))
             if flags & (1 << bit)]
    if len(kinds) == 1:
        counts[kinds[0]] += 1
    if kinds == ['combat']:
        category, = struct.unpack_from('<h', rows, off + 44)
        slot, = struct.unpack_from('<b', rows, off + 46)
        if 1 <= category <= 7 and 0 <= slot < 16:
            combat_valid += 1
        elif len(exceptions) < 10:
            exceptions.append((index, name, category, slot))
print('Action types:', dict(counts))
print('Combat arts with valid growth category and slot:', combat_valid)
print('Other combat actions:', exceptions)
