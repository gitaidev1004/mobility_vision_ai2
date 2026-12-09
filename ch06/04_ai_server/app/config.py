"""서버 설정.

임계값을 환경 변수로 뺀 이유는 운영 중에 바꿔야 하기 때문이다. 영업소마다
조명이 달라서 같은 값으로 모든 지점을 덮을 수 없다. 다만 업무 서버와 값이
어긋나면 화면과 저장 결과가 달라지므로, 두 쪽을 함께 바꾸는 절차를 둔다.
"""

from __future__ import annotations

from functools import lru_cache

from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    """환경 변수에서 읽어 오는 설정값."""

    model_config = SettingsConfigDict(env_prefix="AI_", env_file=".env",
                                      env_file_encoding="utf-8", extra="ignore")

    app_name: str = "rental-ai"
    port: int = 8000

    detector: str = "edge"          # edge | yolo
    yolo_weights: str = "models/plate_yolo11n.pt"
    ocr: str = "template"           # template | easyocr

    detect_auto: float = 0.70
    detect_min: float = 0.35
    ocr_auto: float = 0.80
    ocr_min: float = 0.45

    max_upload_mb: int = 8

    @property
    def max_upload_bytes(self) -> int:
        return self.max_upload_mb * 1024 * 1024


@lru_cache(maxsize=1)
def get_settings() -> Settings:
    """설정을 한 번만 읽어 재사용한다."""
    return Settings()
