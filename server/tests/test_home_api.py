import datetime as dt

from fastapi.testclient import TestClient

from learnmate.clock import FakeClock
from learnmate.models import (
    Chapter,
    Exam,
    Family,
    Material,
    Points,
    SessionChapter,
    StudySession,
    StudyTest,
    Subject,
)

API = "/api/v1"
SUN = dt.datetime(2026, 1, 4, 10, 0)
MON = dt.datetime(2026, 1, 5, 9, 0)
TUE = dt.datetime(2026, 1, 6, 9, 0)
WED = dt.datetime(2026, 1, 7, 15, 0)


def _family(client: TestClient) -> None:
    with client.app.state.session_factory() as db:
        db.add(Family(id=1, child_name="Sam", grade=7, telegram_handle="@parent"))
        db.commit()


def _subject(db, name: str = "Science") -> Subject:
    subject = Subject(name=name, icon="flask")
    db.add(subject)
    db.flush()
    return subject


def _session(db, subject_id, started_at, state="ended") -> StudySession:
    row = StudySession(
        subject_id=subject_id,
        type="learn",
        question_count=5,
        state=state,
        started_at=started_at,
        ended_at=started_at + dt.timedelta(minutes=30),
    )
    db.add(row)
    db.flush()
    return row


def _test(
    db,
    session_id,
    kind="daily",
    status="done",
    pct=None,
    band=None,
    finished_at=None,
    graded=True,
    subject_id=None,
) -> StudyTest:
    row = StudyTest(
        session_id=session_id,
        subject_id=subject_id,
        kind=kind,
        status=status,
        graded=graded,
        score_pct=pct,
        band=band,
        finished_at=finished_at,
    )
    db.add(row)
    db.flush()
    return row


def test_home_404_before_setup(client: TestClient) -> None:
    assert client.get(f"{API}/home").status_code == 404


def test_home_full_summary(client: TestClient) -> None:
    client.app.state.clock = FakeClock(WED)
    _family(client)
    with client.app.state.session_factory() as db:
        science = _subject(db)
        art = _subject(db, "Art")
        db.add(Exam(subject_id=science.id, date=WED.date() + dt.timedelta(days=10)))
        db.add(Exam(subject_id=art.id, date=WED.date() + dt.timedelta(days=20)))
        sun = _session(db, science.id, SUN)
        mon = _session(db, science.id, MON)
        tue = _session(db, science.id, TUE, state="force_ended")
        wed = _session(db, science.id, WED - dt.timedelta(hours=2))
        h = dt.timedelta(hours=1)
        t_sun = _test(db, sun.id, pct=40, band="F", finished_at=SUN + h)
        t_mon = _test(db, mon.id, pct=80, band="B", finished_at=MON + h)
        t_tue = _test(db, tue.id, status="missed", finished_at=TUE + h)
        t_weekly = _test(db, wed.id, "weekly", pct=95, band="A", finished_at=WED - h)
        t_chal = _test(
            db,
            wed.id,
            "challenge",
            pct=70,
            band="C",
            finished_at=WED - h / 2,
            graded=False,
        )
        _test(db, wed.id, "warmup", pct=100, band="A", finished_at=WED, graded=False)
        _test(db, wed.id, "daily", status="in_progress")
        db.add(Points(session_id=wed.id, reason="test", amount=320))
        db.commit()
        ids = (t_sun.id, t_mon.id, t_tue.id, t_weekly.id, t_chal.id)
    r = client.get(f"{API}/home")
    assert r.status_code == 200
    body = r.json()
    assert body["child_name"] == "Sam"
    assert body["grade"] == 7
    assert body["level"]["number"] == 2
    assert body["points"] == 320
    assert body["sessions_this_week"] == 2
    assert body["days_this_week"] == 3
    assert body["average_grade"] == {"score_pct": 88, "band": "B"}
    assert body["today"] == {
        "status": "done",
        "score_pct": 95,
        "band": "A",
        "missed": False,
    }
    rows = body["recent_tests"]
    assert [(row["id"], row["type"]) for row in rows] == [
        (ids[4], "challenge"),
        (ids[3], "weekly"),
        (ids[2], "daily"),
        (ids[1], "daily"),
        (ids[0], "daily"),
    ]
    assert rows[2]["status"] == "missed"
    assert rows[2]["score_pct"] is None
    assert rows[2]["band"] is None
    assert body["next_exam"] == {"subject_name": "Science", "date": "2026-01-17"}
    assert body["telegram_handle"] == "@parent"


def test_home_today_none_and_no_topic(client: TestClient) -> None:
    client.app.state.clock = FakeClock(WED)
    _family(client)
    body = client.get(f"{API}/home").json()
    assert body["today"] == {
        "status": "none",
        "score_pct": None,
        "band": None,
        "missed": False,
    }
    assert set(body["today"]) == {"status", "score_pct", "band", "missed"}
    assert body["average_grade"] is None
    assert body["next_exam"] is None
    assert body["recent_tests"] == []


def test_home_today_ignores_running_session(client: TestClient) -> None:
    client.app.state.clock = FakeClock(WED)
    _family(client)
    with client.app.state.session_factory() as db:
        subject = _subject(db)
        _session(db, subject.id, WED - dt.timedelta(hours=1), state="running")
        db.commit()
    assert client.get(f"{API}/home").json()["today"]["status"] == "none"


def test_home_today_missed_test_is_not_zero(client: TestClient) -> None:
    client.app.state.clock = FakeClock(WED)
    _family(client)
    with client.app.state.session_factory() as db:
        subject = _subject(db)
        wed = _session(db, subject.id, WED - dt.timedelta(hours=1))
        _test(db, wed.id, status="missed")
        db.commit()
    assert client.get(f"{API}/home").json()["today"] == {
        "status": "done",
        "score_pct": None,
        "band": None,
        "missed": True,
    }


def test_home_exam_today_counts_and_day_15_does_not(client: TestClient) -> None:
    client.app.state.clock = FakeClock(WED)
    _family(client)
    with client.app.state.session_factory() as db:
        subject = _subject(db)
        db.add(Exam(subject_id=subject.id, date=WED.date() + dt.timedelta(days=15)))
        db.commit()
    assert client.get(f"{API}/home").json()["next_exam"] is None
    with client.app.state.session_factory() as db:
        db.add(Exam(subject_id=1, date=WED.date()))
        db.commit()
    assert client.get(f"{API}/home").json()["next_exam"]["date"] == "2026-01-07"


def test_recent_tests_limit_and_shape(client: TestClient) -> None:
    with client.app.state.session_factory() as db:
        subject = _subject(db)
        session = _session(db, subject.id, MON)
        material = Material(subject_id=subject.id, title="Plants", kind="upload")
        db.add(material)
        db.flush()
        chapter = Chapter(material_id=material.id, name="Photosynthesis", position=0)
        db.add(chapter)
        db.flush()
        db.add(SessionChapter(session_id=session.id, chapter_id=chapter.id))
        for i in range(7):
            _test(
                db,
                session.id,
                pct=50 + i,
                band="E",
                finished_at=MON + dt.timedelta(hours=i),
            )
        db.commit()
    r = client.get(f"{API}/tests/recent", params={"limit": 6})
    assert r.status_code == 200
    rows = r.json()
    assert len(rows) == 6
    assert [row["score_pct"] for row in rows] == [56, 55, 54, 53, 52, 51]
    assert set(rows[0]) == {
        "id",
        "type",
        "topic",
        "finished_at",
        "status",
        "score_pct",
        "band",
    }
    assert rows[0]["topic"] == "Photosynthesis"


def test_recent_tests_fills_band_for_finished_challenge(client: TestClient) -> None:
    with client.app.state.session_factory() as db:
        subject = _subject(db)
        session = _session(db, subject.id, MON)
        _test(
            db,
            session.id,
            kind="challenge",
            pct=70,
            band=None,
            graded=False,
            finished_at=MON,
        )
        db.commit()
    rows = client.get(f"{API}/tests/recent").json()
    assert rows[0]["type"] == "challenge"
    assert (rows[0]["score_pct"], rows[0]["band"]) == (70, "C")


def test_recent_tests_limit_bounds(client: TestClient) -> None:
    assert client.get(f"{API}/tests/recent", params={"limit": 0}).status_code == 422
    assert client.get(f"{API}/tests/recent", params={"limit": 101}).status_code == 422
