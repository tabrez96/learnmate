"""The parent home summary and the full results list."""

import datetime as dt
from typing import Annotated, Literal

from fastapi import APIRouter, HTTPException, Query, Request
from pydantic import BaseModel

from learnmate.api.deps import AppSettings, DbSession
from learnmate.api.plan import LevelOut
from learnmate.home import service

router = APIRouter(prefix="/api/v1")


class GradeOut(BaseModel):
    score_pct: int
    band: str


class TodayOut(BaseModel):
    status: Literal["none", "done"]
    score_pct: int | None
    band: str | None
    missed: bool


class TestRowOut(BaseModel):
    id: int
    type: Literal["daily", "weekly", "challenge"]
    topic: str | None
    finished_at: dt.datetime | None
    status: Literal["done", "missed"]
    score_pct: int | None
    band: str | None


class NextExamOut(BaseModel):
    subject_name: str
    date: dt.date


class HomeOut(BaseModel):
    child_name: str
    grade: int
    level: LevelOut
    streak_days: int
    points: int
    sessions_this_week: int
    days_this_week: int
    average_grade: GradeOut | None
    today: TodayOut
    recent_tests: list[TestRowOut]
    next_exam: NextExamOut | None
    telegram_handle: str | None


@router.get("/home")
def get_home(request: Request, db: DbSession, settings: AppSettings) -> HomeOut:
    data = service.home(db, settings, request.app.state.clock)
    if data is None:
        raise HTTPException(404, "Family not set up")
    return HomeOut(**data)


@router.get("/tests/recent")
def recent_tests(
    db: DbSession,
    settings: AppSettings,
    limit: Annotated[int, Query(ge=1, le=100)] = 20,
) -> list[TestRowOut]:
    return [TestRowOut(**row) for row in service.test_rows(db, settings, limit)]
