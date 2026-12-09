"""추론 API 테스트.

FastAPI 의 TestClient 는 실제 서버를 띄우지 않고도 라우터를 그대로 호출한다.
lifespan 까지 실행되므로 모델 적재 경로도 함께 시험된다.

이미지는 01_dataset 에서 만든 합성 이미지를 쓴다. 테스트용 이미지를 따로
만들면 실제 파이프라인이 보는 것과 다른 입력을 시험하게 된다.
"""

from __future__ import annotations

from pathlib import Path

import pytest
from fastapi.testclient import TestClient

from app.main import app

DATASET = Path(__file__).resolve().parents[2] / "data" / "dataset" / "images"


@pytest.fixture(scope="module")
def client():
    with TestClient(app) as test_client:
        yield test_client


def _image(name: str) -> bytes:
    return (DATASET / name).read_bytes()


def test_health_shows_current_settings(client):
    """상태 확인은 지금 어떤 설정으로 떠 있는지 알려 줘야 한다."""
    response = client.get("/health")
    assert response.status_code == 200
    body = response.json()
    assert body["status"] == "UP"
    # 2.3 절의 측정 결과가 기본값으로 들어와 있는지 확인한다.
    assert body["enhance_scene"] is False
    assert body["enhance_crop"] is True


def test_entry_returns_plate_number(client):
    """입차 분석은 번호와 판정을 함께 돌려준다."""
    response = client.post(
        "/api/v1/recognition/entry",
        files={"file": ("car.jpg", _image("car_017_day.jpg"), "image/jpeg")},
        data={"camera_id": "CAM-IN-01"},
    )
    assert response.status_code == 200
    body = response.json()
    assert body["success"] is True
    assert body["decision"] in {"AUTO", "REVIEW", "RETAKE"}
    assert 0.0 <= body["score"] <= 1.0
    assert body["candidates"]


def test_exit_returns_alternatives(client):
    """출차 분석은 대체 후보 번호를 함께 돌려준다."""
    response = client.post(
        "/api/v1/recognition/exit",
        files={"file": ("car.jpg", _image("car_001_day.jpg"), "image/jpeg")},
        data={"camera_id": "CAM-OUT-01"},
    )
    assert response.status_code == 200
    body = response.json()
    assert "alternatives" in body
    # 대체 후보에는 1순위 번호가 들어가면 안 된다.
    assert body["plate_number"] not in body["alternatives"]


def test_reject_non_image_content_type(client):
    """이미지가 아닌 파일은 400 으로 거절한다."""
    response = client.post(
        "/api/v1/recognition/entry",
        files={"file": ("note.txt", b"not an image", "text/plain")},
    )
    assert response.status_code == 400
    assert response.json()["code"] == "INVALID_IMAGE"


def test_reject_broken_image(client):
    """확장자만 이미지인 파일도 거절한다."""
    response = client.post(
        "/api/v1/recognition/entry",
        files={"file": ("fake.jpg", b"\xff\xd8\xff\x00broken", "image/jpeg")},
    )
    assert response.status_code == 400
    assert response.json()["code"] == "INVALID_IMAGE"
