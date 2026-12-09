"""AI 서버 설정.

설정을 코드에 박아 두면 주차장마다 서버를 다시 빌드해야 한다. 임계값은
주차장별로 다르고, 특히 그림자가 심한 지상층과 조명이 일정한 지하층은
`confirm_frames` 를 다르게 두는 편이 낫다.
"""
from __future__ import annotations

import os
from dataclasses import dataclass, field


def _float(name: str, default: float) -> float:
    try:
        return float(os.getenv(name, default))
    except ValueError:
        return default


def _int(name: str, default: int) -> int:
    try:
        return int(os.getenv(name, default))
    except ValueError:
        return default


@dataclass(frozen=True)
class Settings:
    """환경 변수로 덮어쓰는 서버 설정."""

    app_name: str = "parking-occupancy-ai"
    version: str = "1.0.0"

    # 탐지기: blob(가중치 불필요) 또는 yolo
    detector: str = field(default_factory=lambda: os.getenv("DETECTOR", "blob"))
    yolo_weights: str = field(
        default_factory=lambda: os.getenv("YOLO_WEIGHTS", "yolo11n.pt"))
    detect_confidence: float = field(
        default_factory=lambda: _float("DETECT_CONF", 0.35))
    suppress_shadow: bool = field(
        default_factory=lambda: os.getenv("SUPPRESS_SHADOW", "1") == "1")

    # 점유 판정 임계값. 4.3 (6)에서 측정으로 고른 값이다.
    occupied_ioa: float = field(
        default_factory=lambda: _float("OCCUPIED_IOA", 0.55))
    free_ioa: float = field(default_factory=lambda: _float("FREE_IOA", 0.20))
    straddle_ioa: float = field(
        default_factory=lambda: _float("STRADDLE_IOA", 0.35))
    confirm_frames: int = field(
        default_factory=lambda: _int("CONFIRM_FRAMES", 3))

    # 경로
    layout_path: str = field(
        default_factory=lambda: os.getenv("LAYOUT_PATH",
                                          "../data/layout/lot_layout.json"))
    background_dir: str = field(
        default_factory=lambda: os.getenv("BACKGROUND_DIR",
                                          "../data/samples/background"))
    output_dir: str = field(
        default_factory=lambda: os.getenv("OUTPUT_DIR", "../data/output/scan"))

    # 같은 카메라의 스캔이 이 간격보다 촘촘하게 들어오면 중복으로 본다.
    min_scan_interval_ms: int = field(
        default_factory=lambda: _int("MIN_SCAN_INTERVAL_MS", 1200))
    max_image_bytes: int = field(
        default_factory=lambda: _int("MAX_IMAGE_BYTES", 8 * 1024 * 1024))


settings = Settings()
