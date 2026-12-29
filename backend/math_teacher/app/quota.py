"""Server-side hard ceilings. Parents' lower limits are enforced on the device too.

In-memory only: counters reset when the process restarts. Move to Redis/Postgres
before real users (see docs). The install id is an anonymous random UUID.
"""
from __future__ import annotations

import time
from collections import defaultdict, deque
from datetime import datetime, timedelta, timezone

IST = timezone(timedelta(hours=5, minutes=30))


class Quota:
    def __init__(self, per_install_daily: int = 30, per_minute: int = 8, global_llm_daily: int = 2000):
        self.per_install_daily = per_install_daily
        self.per_minute = per_minute
        self.global_llm_daily = global_llm_daily
        self._daily: dict[tuple[str, str], int] = defaultdict(int)
        self._recent: dict[str, deque[float]] = defaultdict(deque)
        self._llm: dict[str, int] = defaultdict(int)

    @staticmethod
    def _today() -> str:
        return datetime.now(IST).date().isoformat()

    def check_and_count(self, install_id: str) -> str | None:
        """Return None if allowed (and count it), else 'limit' or 'busy'."""
        now = time.monotonic()
        q = self._recent[install_id]
        while q and now - q[0] > 60:
            q.popleft()
        if len(q) >= self.per_minute:
            return "busy"
        key = (install_id, self._today())
        if self._daily[key] >= self.per_install_daily:
            return "limit"
        q.append(now)
        self._daily[key] += 1
        return None

    def llm_allowed(self) -> bool:
        return self._llm[self._today()] < self.global_llm_daily

    def count_llm(self) -> None:
        self._llm[self._today()] += 1
