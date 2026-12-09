"""AI 추론 서버 API 테스트.

실제 모델 없이도 돌아가도록 OCR 엔진을 테스트용 엔진으로 바꿔 끼운다.
실행: pytest 04_ai_server/tests/test_api.py -v
"""

from __future__ import annotations

import io
import sys
from pathlib import Path

import cv2
import numpy as np
import pytest
from fastapi.testclient import TestClient

sys.path.insert(0, str(Path(__file__).resolve().parent.parent))

from app.main import app  # noqa: E402
from app.services.ocr_service import StubOcrEngine, reset_engine, set_engine  # noqa: E402

PLATE_NUMBER = "12가3456"


@pytest.fixture(autouse=True)
def stub_engine():
    """모든 테스트에서 OCR 엔진을 테스트용으로 교체한다."""
    set_engine(StubOcrEngine(answer=PLATE_NUMBER))
    yield
    reset_engine()


@pytest.fixture
def client() -> TestClient:
    return TestClient(app)


def make_vehicle_image() -> bytes:
    """번호판처럼 보이는 밝은 사각형이 있는 테스트 이미지를 만든다."""
    scene = np.full((480, 640, 3), 70, dtype=np.uint8)
    cv2.rectangle(scene, (120, 120), (520, 360), (140, 40, 40), -1)
    cv2.rectangle(scene, (210, 290), (430, 352), (245, 245, 240), -1)
    cv2.putText(scene, "12 3456", (222, 336), cv2.FONT_HERSHEY_SIMPLEX,
                1.1, (20, 20, 20), 3, cv2.LINE_AA)
    ok, buffer = cv2.imencode(".jpg", scene)
    assert ok
    return buffer.tobytes()


def test_health(client: TestClient) -> None:
    response = client.get("/health")
    assert response.status_code == 200
    body = response.json()
    assert body["status"] == "UP"
    assert body["ocr_engine"] == "stub"


def test_recognize_plate_success(client: TestClient) -> None:
    files = {"file": ("vehicle.jpg", io.BytesIO(make_vehicle_image()), "image/jpeg")}
    data = {"camera_id": "CAM-TEST", "event_type": "ENTRY", "save_image": "false"}
    response = client.post("/api/v1/recognition/plate", files=files, data=data)

    assert response.status_code == 200
    body = response.json()
    assert body["success"] is True
    assert body["plate_number"] == PLATE_NUMBER
    assert body["camera_id"] == "CAM-TEST"
    assert body["decision"] in {"AUTO", "REVIEW"}
    assert body["candidates"], "후보가 하나 이상 있어야 한다"


def test_reject_non_image(client: TestClient) -> None:
    files = {"file": ("note.txt", io.BytesIO(b"hello"), "text/plain")}
    response = client.post("/api/v1/recognition/plate", files=files)

    assert response.status_code == 400
    assert response.json()["code"] == "INVALID_IMAGE"


def test_reject_broken_image(client: TestClient) -> None:
    files = {"file": ("broken.jpg", io.BytesIO(b"\xff\xd8\xff\x00bad"), "image/jpeg")}
    response = client.post("/api/v1/recognition/plate", files=files)

    assert response.status_code == 400
    assert response.json()["code"] == "INVALID_IMAGE"


def test_exit_endpoint(client: TestClient) -> None:
    files = {"file": ("vehicle.jpg", io.BytesIO(make_vehicle_image()), "image/jpeg")}
    response = client.post("/api/v1/recognition/exit", files=files)

    assert response.status_code == 200
    assert response.json()["event_type"] == "EXIT"
