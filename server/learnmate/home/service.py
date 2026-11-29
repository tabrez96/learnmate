"""Database glue for the parent home summary."""

import datetime as dt

from sqlalchemy import func, select
from sqlalchemy.orm import Session

from learnmate.api.family import FAMILY_ID
from learnmate.assess.rules import band_for
from learnmate.clock import Clock
from learnmate.config import Settings
from learnmate.home.rules import (
    ROW_KINDS,
    mean_pct,
    row_type,
    sessions_this_week,
    week_start,
)
from learnmate.models import Exam, Family, StudySession, StudyTest, Subject
from learnmate.plan.service import (
    completed_days,
    local_date,
    progress,
    session_topic,
)


def _topic(db: Session, test: StudyTest) -> str | None:
    topic = session_topic(db, test.session_id) if test.session_id else None
    if topic is None and test.subject_id is not None:
        subject = db.get(Subject, test.subject_id)
        topic = subject.name if subject else None
    return topic


def test_rows(db: Session, settings: Settings, limit: int) -> list[dict]:
    tests = db.scalars(
        select(StudyTest)
        .where(StudyTest.kind.in_(ROW_KINDS), StudyTest.status.in_(("done", "missed")))
        .order_by(
            func.coalesce(StudyTest.finished_at, StudyTest.created_at).desc(),
            StudyTest.id.desc(),
        )
        .limit(limit)
    )
    rows = []
    for t in tests:
        done = t.status == "done"
        band = t.band
        if done and band is None and t.score_pct is not None:
            band = band_for(t.score_pct, settings.grade_bands)
        rows.append(
            {
                "id": t.id,
                "type": row_type(t.kind),
                "topic": _topic(db, t),
                "finished_at": t.finished_at,
                "status": t.status,
                "score_pct": t.score_pct if done else None,
                "band": band if done else None,
            }
        )
    return rows


def _today(db: Session, tz: str, now: dt.datetime) -> dict:
    today = local_date(now, tz)
    none = {"status": "none", "score_pct": None, "band": None, "missed": False}
    candidates = [
        s
        for s in db.scalars(
            select(StudySession).where(
                StudySession.state == "ended",
                StudySession.started_at.is_not(None),
                StudySession.started_at >= now - dt.timedelta(days=2),
            )
        )
        if local_date(s.started_at, tz) == today
    ]
    if not candidates:
        return none
    row = max(candidates, key=lambda s: (s.ended_at or s.started_at, s.id))
    test = db.scalars(
        select(StudyTest)
        .where(
            StudyTest.session_id == row.id,
            StudyTest.graded.is_(True),
            StudyTest.status.in_(("done", "missed")),
        )
        .order_by(StudyTest.id.desc())
        .limit(1)
    ).first()
    if test is None:
        return {**none, "status": "done"}
    done = test.status == "done"
    return {
        "status": "done",
        "score_pct": test.score_pct if done else None,
        "band": test.band if done else None,
        "missed": test.status == "missed",
    }


def _week_average(db: Session, settings: Settings, now: dt.datetime) -> dict | None:
    tz = settings.timezone
    today = local_date(now, tz)
    start = week_start(today)
    finished = db.scalars(
        select(StudyTest).where(
            StudyTest.graded.is_(True),
            StudyTest.status == "done",
            StudyTest.score_pct.is_not(None),
            StudyTest.finished_at >= now - dt.timedelta(days=8),
        )
    )
    pcts = [
        t.score_pct for t in finished if start <= local_date(t.finished_at, tz) <= today
    ]
    pct = mean_pct(pcts)
    if pct is None:
        return None
    return {"score_pct": pct, "band": band_for(pct, settings.grade_bands)}


def _next_exam(db: Session, today: dt.date) -> dict | None:
    row = db.execute(
        select(Exam.date, Subject.name)
        .join(Subject, Subject.id == Exam.subject_id)
        .where(Exam.date >= today, Exam.date <= today + dt.timedelta(days=14))
        .order_by(Exam.date, Exam.id)
        .limit(1)
    ).first()
    return {"subject_name": row.name, "date": row.date} if row else None


def home(db: Session, settings: Settings, clock: Clock) -> dict | None:
    family = db.get(Family, FAMILY_ID)
    if family is None:
        return None
    now = clock.now()
    today = local_date(now, settings.timezone)
    prog = progress(db, settings, clock)
    done_days, elapsed = sessions_this_week(
        completed_days(db, settings.timezone), today
    )
    return {
        "child_name": family.child_name,
        "grade": family.grade,
        "level": prog["level"],
        "streak_days": prog["streak_days"],
        "points": prog["points"],
        "sessions_this_week": done_days,
        "days_this_week": elapsed,
        "average_grade": _week_average(db, settings, now),
        "today": _today(db, settings.timezone, now),
        "recent_tests": test_rows(db, settings, 5),
        "next_exam": _next_exam(db, today),
        "telegram_handle": family.telegram_handle,
    }
