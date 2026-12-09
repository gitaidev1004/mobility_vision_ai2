"""판정 API 테스트.

판정 규칙 자체는 파이썬 단위 테스트(test_plate_match.py)에서 확인하고,
여기서는 HTTP 로 오갈 때 모양이 깨지지 않는지만 본다.
"""

from __future__ import annotations

from fastapi.testclient import TestClient

from app.main import app

client = TestClient(app)


def test_health_reports_actual_components() -> None:
    response = client.get("/api/v1/health")
    assert response.status_code == 200
    body = response.json()
    assert body["status"] == "ok"
    assert body["detector"] in ("edge", "yolo11")
    assert body["thresholds"]["ocrAuto"] == 0.80


def test_match_text_exact() -> None:
    response = client.post("/api/v1/match/text", json={
        "reservedPlate": "34허1721", "rawText": "34허1721",
        "detectConfidence": 0.92, "ocrConfidence": 0.88})
    assert response.status_code == 200
    body = response.json()
    assert body["verdict"] == "EXACT"
    assert body["autoProceed"] is True


def test_match_text_one_digit_goes_to_review() -> None:
    response = client.post("/api/v1/match/text", json={
        "reservedPlate": "34허1721", "rawText": "34허1727",
        "detectConfidence": 0.92, "ocrConfidence": 0.88})
    body = response.json()
    assert body["verdict"] == "LIKELY"
    assert body["needsReview"] is True
    assert body["diffs"][0]["kind"] == "DIGIT"


def test_match_text_hangul_is_never_substituted() -> None:
    response = client.post("/api/v1/match/text", json={
        "reservedPlate": "34허1721", "rawText": "34하1721",
        "detectConfidence": 0.93, "ocrConfidence": 0.90})
    body = response.json()
    assert body["verdict"] == "MISMATCH"
    assert body["diffs"][0]["kind"] == "HANGUL"


def test_match_text_rejects_out_of_range_confidence() -> None:
    response = client.post("/api/v1/match/text", json={
        "reservedPlate": "34허1721", "rawText": "34허1721",
        "detectConfidence": 1.4, "ocrConfidence": 0.9})
    assert response.status_code == 422
