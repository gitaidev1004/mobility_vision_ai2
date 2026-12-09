"""인식 API 테스트. 합성 이미지를 만들어 그대로 올린다."""

from __future__ import annotations

import cv2
import numpy as np
from fastapi.testclient import TestClient

from app.main import app

client = TestClient(app)


def fake_jpeg() -> bytes:
    """번호판이 없는 단색 이미지. 미검출 경로를 확인하는 용도다."""
    image = np.full((480, 640, 3), 90, dtype=np.uint8)
    return cv2.imencode(".jpg", image)[1].tobytes()


def test_root() -> None:
    assert client.get("/").status_code == 200


def test_recognition_without_plate_returns_422() -> None:
    response = client.post("/api/v1/recognition/plate",
                           files={"image": ("empty.jpg", fake_jpeg(), "image/jpeg")})
    assert response.status_code == 422
    assert response.json()["detail"]["code"] == "PLATE_NOT_FOUND"


def test_recognition_rejects_broken_file() -> None:
    response = client.post("/api/v1/recognition/plate",
                           files={"image": ("broken.jpg", b"not-an-image", "image/jpeg")})
    assert response.status_code == 400
    assert response.json()["detail"]["code"] == "INVALID_IMAGE"
