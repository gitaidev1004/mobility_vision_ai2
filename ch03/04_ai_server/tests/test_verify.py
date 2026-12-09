"""차량 확인 API 테스트.

    pytest 04_ai_server/tests -v

이미지는 01_dataset 이 만든 합성 사진을 그대로 쓴다. 정답은
manifest.json 에 있으므로 테스트가 정답을 따로 들고 있지 않아도 된다.
"""

from __future__ import annotations

import json
from pathlib import Path

import pytest
from fastapi.testclient import TestClient

from app.config import get_settings
from app.main import app

SAMPLES = Path("data/samples")
TOKEN = {"X-Service-Token": get_settings().service_token}


@pytest.fixture(scope="module")
def client() -> TestClient:
    return TestClient(app)


@pytest.fixture(scope="module")
def manifest() -> list[dict]:
    return json.loads((SAMPLES / "manifest.json").read_text(encoding="utf-8"))["items"]


def post_verify(client, name, registered="", reserved=""):
    with (SAMPLES / name).open("rb") as handle:
        return client.post(
            "/api/v1/visit/verify",
            headers=TOKEN,
            data={"gate_code": "GATE-01", "registered": registered,
                  "reserved": reserved},
            files={"image": (name, handle, "image/jpeg")})


def test_health(client):
    response = client.get("/api/v1/health")
    assert response.status_code == 200
    assert response.json()["status"] == "UP"


def test_registered_vehicle(client, manifest):
    item = manifest[0]
    response = post_verify(client, item["file"], registered=item["plate"])
    assert response.status_code == 200
    body = response.json()
    assert body["plate_number"] == item["plate"]
    assert body["visit_class"] == "REGISTERED"
    assert body["needs_review"] is False


def test_unknown_vehicle(client, manifest):
    item = manifest[0]
    response = post_verify(client, item["file"], registered="99허9999")
    assert response.json()["visit_class"] in ("UNKNOWN", "SIMILAR", "UNREADABLE")


def test_token_required(client, manifest):
    name = manifest[0]["file"]
    with (SAMPLES / name).open("rb") as handle:
        response = client.post(
            "/api/v1/visit/verify",
            data={"gate_code": "GATE-01"},
            files={"image": (name, handle, "image/jpeg")})
    assert response.status_code == 401
    assert response.json()["code"] == "UNAUTHORIZED"


def test_reject_non_image(client):
    response = client.post(
        "/api/v1/visit/verify", headers=TOKEN,
        data={"gate_code": "GATE-01"},
        files={"image": ("note.txt", b"hello", "text/plain")})
    assert response.status_code == 415


def test_rematch_uses_corrected_plate(client):
    response = client.post("/api/v1/visit/rematch", headers=TOKEN,
                           data={"gate_code": "GATE-01",
                                 "plate_number": "12가3456",
                                 "reserved": "12가3456"})
    body = response.json()
    assert body["visit_class"] == "RESERVED"
    assert body["ocr_confidence"] == 1.0
