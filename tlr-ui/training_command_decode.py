"""Read a generated menu-command row, without touching game memory.

Field offsets are from PLAN_BTL_DT_US metadata. UI mapping was checked against
UJyoBattleCommandWindow::GetCommandData. A live memory adapter is still needed.
"""
from dataclasses import dataclass
from struct import unpack_from

ROW_SIZE = 3084
TARGET_COUNT = 8
TARGET_STRIDE = 384
COMMAND_COUNT = 5
UNIT_COUNT = 5
UNIT_STRIDE = 60


@dataclass(frozen=True)
class UnitAction:
    unit_slot: int
    action_id: int
    target_id: int
    ltu_id: int


@dataclass(frozen=True)
class MenuCommand:
    union_id: int
    target_id: int
    command_id: int
    command_slot: int
    ap: int
    actions: tuple


def decode(row: bytes, target_id: int, command_id: int) -> MenuCommand:
    if len(row) != ROW_SIZE:
        raise ValueError('invalid menu row size')
    if target_id == -1 or command_id == -1:
        raise ValueError('invalid target or command')
    i32 = lambda offset: unpack_from('<i', row, offset)[0]
    matches = []
    for target_slot in range(TARGET_COUNT):
        base = target_slot * TARGET_STRIDE
        if i32(4 + base) != target_id:
            continue
        for slot in range(COMMAND_COUNT):
            if i32(8 + base + 4 * slot) == command_id:
                actions = []
                for unit in range(UNIT_COUNT):
                    off = 88 + base + unit * UNIT_STRIDE + 4 * slot
                    action_id = i32(off)
                    if action_id != -1:
                        actions.append(UnitAction(unit, action_id, i32(off + 20), i32(off + 40)))
                matches.append(MenuCommand(i32(0), target_id, command_id, slot,
                                           i32(28 + base + 4 * slot), tuple(actions)))
    if len(matches) != 1:
        raise ValueError('menu command missing or ambiguous')
    return matches[0]
