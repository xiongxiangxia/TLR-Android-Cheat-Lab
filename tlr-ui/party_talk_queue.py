"""Reference model for the All mode's pending equipment requests."""

from collections import deque
from dataclasses import dataclass


@dataclass(frozen=True)
class Request:
    unit: int
    table: int
    slot: int
    item: int


class EquipmentRequests:
    """Keep pending candidates outside the game's fixed dialogue table.

    The candidate generator supplies native-eligible requests in display order.
    Inventory rows are re-read just before a request is shown.
    """

    def __init__(self, candidates, active_units):
        self.pending = deque(dict.fromkeys(
            request for request in candidates if request.unit in active_units))

    def next(self, active_units, inventory_key):
        """Return one request still backed by its original inventory row."""
        while self.pending:
            request = self.pending.popleft()
            if (request.unit in active_units
                    and inventory_key(request.table, request.slot) == request.item):
                return request
        return None
