"""추론 서버 설정.

1장의 설정에 2장에서 필요한 값 네 가지를 더했다. 입차·출차 카메라를 구분하는
기본값, 동시 처리 제한, 추론 제한 시간, 그리고 장면 보정 스위치다.

장면 보정 스위치를 설정으로 빼 둔 이유가 있다. 2.3 절의 측정에서 장면 전체
보정이 성능을 떨어뜨리는 것이 드러나 기본값을 False 로 두었지만, 카메라를
바꾸거나 조명 환경이 달라지면 결론도 달라질 수 있다. 코드를 고치지 않고
환경 변수만으로 다시 켜 측정할 수 있어야 한다.
"""

from __future__ import annotations

from functools import lru_cache
from pathlib import Path

from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    """환경 변수로 주입되는 서버 설정값."""

    model_config = SettingsConfigDict(
        env_file=".env", env_file_encoding="utf-8", extra="ignore"
    )

    app_name: str = "Parking Plate Recognition Server"
    app_version: str = "2.0.0"

    # 모델과 OCR
    plate_weights: Path = Path("models/plate_yolo11n.pt")
    ocr_engine: str = "template"          # easyocr | template
    ocr_languages: str = "ko,en"

    # 전처리 적용 범위 (2.3 절 (9) 의 측정 결과가 기본값의 근거다)
    enhance_scene: bool = False
    enhance_crop: bool = True

    # 신뢰도 임계값
    detect_auto: float = 0.70
    detect_min: float = 0.35
    ocr_auto: float = 0.80
    ocr_min: float = 0.45

    # 업로드 제한
    max_upload_mb: int = 10
    allowed_content_types: str = "image/jpeg,image/png,image/bmp"

    # 동시 처리. 추론은 CPU 를 꽉 채우므로 무제한으로 받으면 모두 느려진다.
    max_concurrency: int = 4
    inference_timeout_sec: float = 5.0

    # 결과 이미지 저장 경로
    storage_dir: Path = Path("data/server")
    save_images: bool = True

    cors_origins: str = "http://localhost:5173,http://127.0.0.1:5173"

    @property
    def max_upload_bytes(self) -> int:
        return self.max_upload_mb * 1024 * 1024

    @property
    def content_type_set(self) -> set[str]:
        return {item.strip() for item in self.allowed_content_types.split(",")}

    @property
    def language_list(self) -> list[str]:
        return [item.strip() for item in self.ocr_languages.split(",") if item.strip()]

    @property
    def origin_list(self) -> list[str]:
        return [item.strip() for item in self.cors_origins.split(",") if item.strip()]


@lru_cache(maxsize=1)
def get_settings() -> Settings:
    """설정 객체를 한 번만 만들어 재사용한다."""
    return Settings()
