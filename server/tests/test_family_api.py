import datetime as dt
import re

from fastapi import FastAPI
from fastapi.testclient import TestClient
from sqlalchemy import select

from learnmate.clock import FakeClock
from learnmate.models import Family, Outbox
from learnmate.passwords import verify_password

SETUP = {"child_name": "Omar", "grade": 7}
OLD_FALLBACK = "first password"
NEW_FALLBACK = "second password"


def _family(app: FastAPI) -> Family:
    with app.state.session_factory() as db:
        family = db.get(Family, 1)
        assert family is not None
        return family


def test_get_before_setup_is_404(client: TestClient) -> None:
    assert client.get("/api/v1/family").status_code == 404


def test_put_then_get_uses_defaults(client: TestClient) -> None:
    assert client.put("/api/v1/family", json=SETUP).status_code == 200
    body = client.get("/api/v1/family").json()
    assert body["child_name"] == "Omar"
    assert body["grade"] == 7
    assert body["inactivity_warn_s"] == 240
    assert body["inactivity_lock_s"] == 300
    assert body["outside_books_allowed"] is True
    assert body["telegram_connected"] is False
    assert body["fallback_set"] is False


def test_put_round_trips_all_fields(client: TestClient) -> None:
    payload = {
        "child_name": "Mia",
        "grade": 9,
        "outside_books_allowed": False,
        "inactivity_warn_s": 100,
        "inactivity_lock_s": 150,
    }
    client.put("/api/v1/family", json=payload)
    body = client.get("/api/v1/family").json()
    assert {k: body[k] for k in payload} == payload


def test_name_is_stripped(client: TestClient) -> None:
    client.put("/api/v1/family", json={"child_name": "  Omar ", "grade": 7})
    assert client.get("/api/v1/family").json()["child_name"] == "Omar"


def test_partial_put_keeps_earlier_values(client: TestClient) -> None:
    client.put(
        "/api/v1/family",
        json={**SETUP, "inactivity_warn_s": 120, "inactivity_lock_s": 200},
    )
    client.put("/api/v1/family", json={"child_name": "Omar K", "grade": 8})
    body = client.get("/api/v1/family").json()
    assert body["child_name"] == "Omar K"
    assert body["grade"] == 8
    assert (body["inactivity_warn_s"], body["inactivity_lock_s"]) == (120, 200)


def test_grade_out_of_range_is_422(client: TestClient) -> None:
    for grade in (4, 11):
        response = client.put("/api/v1/family", json={**SETUP, "grade": grade})
        assert response.status_code == 422


def test_warn_not_below_lock_is_422(client: TestClient) -> None:
    client.put("/api/v1/family", json=SETUP)
    response = client.put(
        "/api/v1/family",
        json={**SETUP, "inactivity_warn_s": 300, "inactivity_lock_s": 300},
    )
    assert response.status_code == 422
    body = client.get("/api/v1/family").json()
    assert (body["inactivity_warn_s"], body["inactivity_lock_s"]) == (240, 300)


def test_warn_not_below_lock_on_first_put_saves_nothing(client: TestClient) -> None:
    response = client.put("/api/v1/family", json={**SETUP, "inactivity_warn_s": 400})
    assert response.status_code == 422
    assert client.get("/api/v1/family").status_code == 404


def test_fallback_stored_only_as_argon2id_hash(
    client: TestClient, app: FastAPI
) -> None:
    client.put("/api/v1/family", json=SETUP)
    assert (
        client.put("/api/v1/family/fallback", json={"password": "correct horse"})
    ).status_code == 204
    family = _family(app)
    assert family.fallback_hash is not None
    assert family.fallback_hash.startswith("$argon2id$")
    columns = (c.key for c in Family.__table__.columns)
    assert all("correct horse" not in str(getattr(family, c)) for c in columns)
    assert verify_password("correct horse", family.fallback_hash)
    body = client.get("/api/v1/family").json()
    assert body["fallback_set"] is True
    assert "fallback_hash" not in body


def test_fallback_too_short_is_422(client: TestClient) -> None:
    client.put("/api/v1/family", json=SETUP)
    response = client.put("/api/v1/family/fallback", json={"password": "1234567"})
    assert response.status_code == 422


def test_change_fallback_needs_current_password(
    client: TestClient, app: FastAPI
) -> None:
    client.put("/api/v1/family", json=SETUP)
    client.put("/api/v1/family/fallback", json={"password": "first password"})
    url = "/api/v1/family/fallback"
    assert client.put(url, json={"password": "second password"}).status_code == 403
    wrong = {"password": "second password", "current_password": "nope nope"}
    assert client.put(url, json=wrong).status_code == 403
    right = {"password": "second password", "current_password": "first password"}
    assert client.put(url, json=right).status_code == 204
    assert verify_password("second password", _family(app).fallback_hash)


def test_fallback_before_setup_is_409(client: TestClient) -> None:
    response = client.put("/api/v1/family/fallback", json={"password": "correct horse"})
    assert response.status_code == 409


def test_telegram_code_is_stored_and_replaced(client: TestClient, app: FastAPI) -> None:
    client.put("/api/v1/family", json=SETUP)
    first = client.post("/api/v1/family/telegram-code")
    second = client.post("/api/v1/family/telegram-code")
    assert first.status_code == second.status_code == 201
    codes = [first.json()["code"], second.json()["code"]]
    assert all(len(c) == 16 and int(c, 16) >= 0 for c in codes)
    assert codes[0] != codes[1]
    assert _family(app).telegram_link_code == codes[1]
    assert "telegram_link_code" not in client.get("/api/v1/family").json()


def test_telegram_code_before_setup_is_409(client: TestClient) -> None:
    assert client.post("/api/v1/family/telegram-code").status_code == 409


def test_get_family_returns_telegram_handle(client: TestClient, app: FastAPI) -> None:
    client.put("/api/v1/family", json=SETUP)
    before = client.get("/api/v1/family").json()
    assert before["telegram_connected"] is False
    assert before["telegram_handle"] is None
    with app.state.session_factory() as db:
        family = db.get(Family, 1)
        family.telegram_chat_id = 42
        family.telegram_handle = "omars_parent"
        db.commit()
    after = client.get("/api/v1/family").json()
    assert after["telegram_connected"] is True
    assert after["telegram_handle"] == "omars_parent"


def _connect_telegram(app: FastAPI) -> None:
    with app.state.session_factory() as db:
        family = db.get(Family, 1)
        family.telegram_chat_id = 42
        db.commit()


def _outbox(app: FastAPI) -> list[str]:
    with app.state.session_factory() as db:
        return list(db.scalars(select(Outbox.text).order_by(Outbox.id)))


def _request_code(client: TestClient, app: FastAPI) -> str:
    assert client.post("/api/v1/family/fallback/code").status_code == 204
    match = re.search(r"\b(\d{6})\b", _outbox(app)[-1])
    assert match
    return match.group(1)


def _ready(client: TestClient, app: FastAPI) -> None:
    client.put("/api/v1/family", json=SETUP)
    client.put("/api/v1/family/fallback", json={"password": OLD_FALLBACK})
    _connect_telegram(app)


def _with_code(code: str, new: str = NEW_FALLBACK) -> dict[str, str]:
    return {"password": new, "telegram_code": code}


def test_get_family_reports_fallback_set_at(client: TestClient, app: FastAPI) -> None:
    app.state.clock = FakeClock(dt.datetime(2026, 11, 2, 8, 30))
    client.put("/api/v1/family", json=SETUP)
    assert client.get("/api/v1/family").json()["fallback_set_at"] is None
    client.put("/api/v1/family/fallback", json={"password": OLD_FALLBACK})
    body = client.get("/api/v1/family").json()
    assert body["fallback_set_at"] == "2026-11-02T08:30:00"


def test_telegram_test_queues_message(client: TestClient, app: FastAPI) -> None:
    client.put("/api/v1/family", json=SETUP)
    _connect_telegram(app)
    assert client.post("/api/v1/family/telegram-test").status_code == 204
    texts = _outbox(app)
    assert len(texts) == 1
    assert "Test message" in texts[0]
    assert "Omar" in texts[0]


def test_telegram_test_without_telegram_is_409(
    client: TestClient, app: FastAPI
) -> None:
    client.put("/api/v1/family", json=SETUP)
    assert client.post("/api/v1/family/telegram-test").status_code == 409
    assert _outbox(app) == []


def test_telegram_test_before_setup_is_409(client: TestClient) -> None:
    assert client.post("/api/v1/family/telegram-test").status_code == 409


def test_fallback_code_queues_six_digits(client: TestClient, app: FastAPI) -> None:
    _ready(client, app)
    code = _request_code(client, app)
    family = _family(app)
    assert family.fallback_code_hash is not None
    assert family.fallback_code_hash.startswith("$argon2id$")
    assert code not in family.fallback_code_hash


def test_fallback_code_without_telegram_is_409(client: TestClient) -> None:
    client.put("/api/v1/family", json=SETUP)
    client.put("/api/v1/family/fallback", json={"password": OLD_FALLBACK})
    assert client.post("/api/v1/family/fallback/code").status_code == 409


def test_fallback_code_without_password_is_409(
    client: TestClient, app: FastAPI
) -> None:
    client.put("/api/v1/family", json=SETUP)
    _connect_telegram(app)
    assert client.post("/api/v1/family/fallback/code").status_code == 409


def test_change_fallback_with_telegram_code(client: TestClient, app: FastAPI) -> None:
    app.state.clock = FakeClock(dt.datetime(2026, 11, 2, 8, 30))
    _ready(client, app)
    code = _request_code(client, app)
    app.state.clock.advance(seconds=60)
    assert (
        client.put("/api/v1/family/fallback", json=_with_code(code)).status_code == 204
    )
    family = _family(app)
    assert verify_password(NEW_FALLBACK, family.fallback_hash)
    assert family.fallback_set_at == dt.datetime(2026, 11, 2, 8, 31)


def test_fallback_code_is_single_use(client: TestClient, app: FastAPI) -> None:
    _ready(client, app)
    code = _request_code(client, app)
    url = "/api/v1/family/fallback"
    assert client.put(url, json=_with_code(code)).status_code == 204
    assert client.put(url, json=_with_code(code, "third password")).status_code == 403


def test_fallback_code_expires_after_ten_minutes(
    client: TestClient, app: FastAPI
) -> None:
    app.state.clock = FakeClock(dt.datetime(2026, 11, 2, 8, 30))
    _ready(client, app)
    code = _request_code(client, app)
    app.state.clock.advance(seconds=601)
    assert (
        client.put("/api/v1/family/fallback", json=_with_code(code)).status_code == 403
    )


def test_wrong_code_five_times_clears_it(client: TestClient, app: FastAPI) -> None:
    _ready(client, app)
    code = _request_code(client, app)
    wrong = "000000" if code != "000000" else "111111"
    url = "/api/v1/family/fallback"
    for _ in range(5):
        assert client.put(url, json=_with_code(wrong)).status_code == 403
    assert _family(app).fallback_code_hash is None
    assert client.put(url, json=_with_code(code)).status_code == 403


def test_new_code_replaces_the_old_one(client: TestClient, app: FastAPI) -> None:
    _ready(client, app)
    first = _request_code(client, app)
    second = _request_code(client, app)
    url = "/api/v1/family/fallback"
    if first != second:
        assert client.put(url, json=_with_code(first)).status_code == 403
    assert client.put(url, json=_with_code(second)).status_code == 204


def test_telegram_code_must_be_six_digits(client: TestClient, app: FastAPI) -> None:
    _ready(client, app)
    response = client.put("/api/v1/family/fallback", json=_with_code("12345"))
    assert response.status_code == 422
