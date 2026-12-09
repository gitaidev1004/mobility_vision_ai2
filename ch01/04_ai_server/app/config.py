"""AI 추론 서버 설정.

설정값을 코드에 직접 쓰지 않고 환경 변수로 분리하면, 개발 PC와 운영
서버에서 같은 코드를 그대로 쓸 수 있다. pydantic-settings 는 .env 파일과
환경 변수를 자동으로 읽어 타입까지 검증해 준다.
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

    app_name: str = "Vision AI Recognition Server"
    app_version: str = "1.0.0"

    # 모델과 OCR
    plate_weights: Path = Path("models/plate_yolo.pt")
    ocr_engine: str = "easyocr"            # easyocr | stub
    ocr_languages: str = "ko,en"

    # 업로드 제한
    max_upload_mb: int = 10
    allowed_content_types: str = "image/jpeg,image/png,image/bmp"

    # 결과 이미지 저장 경로
    storage_dir: Path = Path("data/server")

    # CORS 허용 출처(Vue 개발 서버)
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
    """설정 객체를 한 번만 만들어 재사용한다(캐시)."""
    return Settings()
