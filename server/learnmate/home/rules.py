"""Home summary rules. Pure: no database, no clock."""

import datetime as dt
from collections.abc import Iterable

ROW_KINDS = ("daily", "weekly", "surprise", "test_only", "challenge")


def week_start(today: dt.date) -> dt.date:
    return today - dt.timedelta(days=today.weekday())


def sessions_this_week(days: Iterable[dt.date], today: dt.date) -> tuple[int, int]:
    """(distinct days with a completed session from Monday to today, days elapsed this week)."""
    start = week_start(today)
    done = {d for d in days if start <= d <= today}
    return len(done), today.weekday() + 1


def mean_pct(pcts: list[int]) -> int | None:
    if not pcts:
        return None
    total, n = sum(pcts), len(pcts)
    # Round half up, same as assess.rules.score_pct.
    return (2 * total + n) // (2 * n)


def row_type(kind: str) -> str:
    """The parent sees three types: weekly, challenge, and daily for every other graded test."""
    return kind if kind in ("weekly", "challenge") else "daily"
