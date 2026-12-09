"""AI 추론 서버 설정.

1장에서 만든 설정 틀을 그대로 쓰되 3장에서 쓸 값 세 가지를 더한다.
대조 목록 상한(max_pool_size), 번호를 믿기 시작하는 기준(trust_floor),
그리고 업무 서버만 호출할 수 있게 하는 공유 키(service_token)다.

공유 키를 설정에 둔 이유가 있다. 이 서버는 요청 본문에 입주민 차량번호
목록을 받는다. 누구나 호출할 수 있으면 단지의 등록 차량 목록을 통째로
확인하는 수단이 되므로, 망 분리와 별개로 한 겹 더 막아 둔다.
"""

from __future__ import annotations

from functools import lru_cache
from pathlib import Path

from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    """환경 변수로 주입되는 서버 설정값."""

    model_config = SettingsConfigDict(
        env_file=".env", env_file_encoding="utf-8", extra="ignore")

    app_name: str = "Visit Vehicle Verification Server"
    app_version: str = "1.0.0"

    plate_weights: Path = Path("models/plate_yolo.pt")
    ocr_engine: str = "easyocr"            # easyocr | template
    ocr_languages: str = "ko,en"

    max_upload_mb: int = 10
    allowed_content_types: str = "image/jpeg,image/png,image/bmp"

    # 업무 서버가 한 번에 밀어 넣을 수 있는 대조 번호 개수
    max_pool_size: int = 500
    # 이 아래의 인식 신뢰도는 번호 자체를 믿지 않는다
    trust_floor: float = 0.55
    # 업무 서버만 호출하도록 막는 공유 키
    service_token: str = "change-me-in-production"

    storage_dir: Path = Path("data/server")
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
