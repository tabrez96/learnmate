import datetime as dt

from learnmate.models import (
    Chapter,
    SessionChapter,
    SessionMaterial,
    StudySession,
    StudyTest,
)

PDF = b"%PDF-1.4\nhello"


def _material(client, subject_id: int, app, chapters: int = 2) -> int:
    r = client.post(
        f"/api/v1/subjects/{subject_id}/materials",
        files={"files": ("a.pdf", PDF, "application/pdf")},
    )
    material_id = r.json()["id"]
    with app.state.session_factory() as db:
        for i in range(chapters):
            db.add(Chapter(material_id=material_id, name=f"Ch {i + 1}", position=i))
        db.commit()
    return material_id


def _chapter_ids(app, material_id: int) -> list[int]:
    with app.state.session_factory() as db:
        return [
            c.id
            for c in db.query(Chapter)
            .filter(Chapter.material_id == material_id)
            .order_by(Chapter.position)
        ]


def _session(
    app,
    *,
    materials=(),
    chapters=(),
    day=1,
    status="done",
    score=80,
    band="B",
    graded=True,
):
    with app.state.session_factory() as db:
        session = StudySession(type="learn", question_count=5)
        db.add(session)
        db.flush()
        for m in materials:
            db.add(SessionMaterial(session_id=session.id, material_id=m))
        for c in chapters:
            db.add(SessionChapter(session_id=session.id, chapter_id=c))
        db.add(
            StudyTest(
                session_id=session.id,
                kind="daily",
                status=status,
                graded=graded,
                score_pct=score,
                band=band,
                created_at=dt.datetime(2026, 1, day),
                finished_at=dt.datetime(2026, 1, day, 10),
            )
        )
        db.commit()


def _listed(client, subject_id: int) -> dict[int, dict]:
    rows = client.get(f"/api/v1/subjects/{subject_id}/materials").json()
    return {m["id"]: m for m in rows}


def _setup(client, app):
    subject = client.post("/api/v1/subjects", json={"name": "Science"}).json()
    material_id = _material(client, subject["id"], app)
    return subject["id"], material_id, _chapter_ids(app, material_id)


def test_material_without_tests_has_no_last_result(client, app):
    subject_id, material_id, _ = _setup(client, app)
    m = _listed(client, subject_id)[material_id]
    assert m["last_result"] is None
    assert [c["last_result"] for c in m["chapters"]] == [None, None]


def test_material_last_result_is_latest_done_graded_test(client, app):
    subject_id, material_id, _ = _setup(client, app)
    _session(app, materials=[material_id], day=1, score=60, band="D")
    _session(app, materials=[material_id], day=3, score=92, band="A")
    result = _listed(client, subject_id)[material_id]["last_result"]
    assert result == {"score_pct": 92, "band": "A", "at": "2026-01-03T10:00:00"}


def test_missed_and_ungraded_tests_are_ignored(client, app):
    subject_id, material_id, _ = _setup(client, app)
    _session(app, materials=[material_id], day=1, score=70, band="C")
    _session(app, materials=[material_id], day=2, status="missed", score=None)
    _session(app, materials=[material_id], day=3, graded=False, score=100, band="A")
    result = _listed(client, subject_id)[material_id]["last_result"]
    assert result["score_pct"] == 70
    assert result["band"] == "C"


def test_chapter_result_from_session_chapter(client, app):
    subject_id, material_id, (ch1, _) = _setup(client, app)
    _session(app, chapters=[ch1], score=85, band="B")
    m = _listed(client, subject_id)[material_id]
    assert m["last_result"] is None
    first, second = m["chapters"]
    assert first["last_result"]["score_pct"] == 85
    assert second["last_result"] is None


def test_chapter_inherits_material_session_result(client, app):
    subject_id, material_id, _ = _setup(client, app)
    _session(app, materials=[material_id], score=74, band="C")
    m = _listed(client, subject_id)[material_id]
    assert [c["last_result"]["score_pct"] for c in m["chapters"]] == [74, 74]


def test_chapter_takes_later_of_direct_and_material_result(client, app):
    subject_id, material_id, (ch1, _) = _setup(client, app)
    _session(app, chapters=[ch1], day=1, score=50, band="E")
    _session(app, materials=[material_id], day=2, score=90, band="A")
    first, second = _listed(client, subject_id)[material_id]["chapters"]
    assert first["last_result"]["score_pct"] == 90
    assert second["last_result"]["score_pct"] == 90


def test_chapter_keeps_direct_result_when_it_is_later(client, app):
    subject_id, material_id, (ch1, _) = _setup(client, app)
    _session(app, materials=[material_id], day=1, score=50, band="E")
    _session(app, chapters=[ch1], day=2, score=88, band="B")
    first, second = _listed(client, subject_id)[material_id]["chapters"]
    assert first["last_result"]["score_pct"] == 88
    assert second["last_result"]["score_pct"] == 50


def test_other_material_tests_do_not_leak(client, app):
    subject_id, material_id, _ = _setup(client, app)
    other = _material(client, subject_id, app)
    _session(app, materials=[other], score=95, band="A")
    listed = _listed(client, subject_id)
    assert listed[material_id]["last_result"] is None
    assert listed[other]["last_result"]["score_pct"] == 95
    assert all(c["last_result"] is None for c in listed[material_id]["chapters"])


def test_single_material_endpoint_has_last_result(client, app):
    _, material_id, _ = _setup(client, app)
    _session(app, materials=[material_id], score=81, band="B")
    body = client.get(f"/api/v1/materials/{material_id}").json()
    assert body["last_result"]["score_pct"] == 81


def test_deleted_session_no_longer_counts(client, app):
    subject_id, material_id, _ = _setup(client, app)
    _session(app, materials=[material_id], score=81, band="B")
    with app.state.session_factory() as db:
        db.delete(db.query(StudySession).one())
        db.commit()
    assert _listed(client, subject_id)[material_id]["last_result"] is None
