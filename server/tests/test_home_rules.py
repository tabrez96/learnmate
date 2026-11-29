import datetime as dt

from learnmate.home.rules import mean_pct, row_type, sessions_this_week, week_start


def test_week_start_is_monday() -> None:
    monday = dt.date(2026, 1, 5)
    assert week_start(dt.date(2026, 1, 7)) == monday
    assert week_start(monday) == monday
    assert week_start(dt.date(2026, 1, 11)) == monday


def test_sessions_this_week_counts_distinct_days() -> None:
    days = [
        dt.date(2026, 1, 4),
        dt.date(2026, 1, 5),
        dt.date(2026, 1, 5),
        dt.date(2026, 1, 7),
    ]
    assert sessions_this_week(days, dt.date(2026, 1, 7)) == (2, 3)


def test_sessions_this_week_on_monday() -> None:
    assert sessions_this_week([], dt.date(2026, 1, 5)) == (0, 1)


def test_mean_pct() -> None:
    assert mean_pct([]) is None
    assert mean_pct([80, 95]) == 88
    assert mean_pct([70]) == 70


def test_row_type() -> None:
    for kind in ("daily", "surprise", "test_only"):
        assert row_type(kind) == "daily"
    assert row_type("weekly") == "weekly"
    assert row_type("challenge") == "challenge"
