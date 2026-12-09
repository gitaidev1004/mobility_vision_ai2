"""OCR 엔진을 서버에서 한 번만 만들어 재사용하는 서비스.

OCR 모델 로딩에는 수 초가 걸린다. 요청마다 새로 만들면 응답이 느려지고
메모리도 낭비된다. 그래서 프로세스당 하나만 만들어 공유한다.
"""

from __future__ import annotations

from typing import Protocol

import numpy as np

from ..config import Settings
from ..errors import ModelNotReadyError
from ..vision import plate_rules

ALLOWED = "0123456789" + "".join(sorted(plate_rules.ALL_HANGUL))


class OcrEngine(Protocol):
    """OCR 엔진 공통 규약."""

    name: str

    def read(self, image: np.ndarray) -> tuple[str, float]:
        ...


class EasyOcrEngine:
    """EasyOCR 기반 엔진."""

    name = "easyocr"

    def __init__(self, languages: list[str]) -> None:
        try:
            import easyocr
        except ImportError as exc:  # 설치 안내를 명확히 남긴다.
            raise ModelNotReadyError(
                "OCR 엔진을 불러오지 못했다.",
                detail="pip install easyocr 로 설치한 뒤 서버를 다시 시작한다.",
            ) from exc

        self.reader = easyocr.Reader(languages, gpu=False, verbose=False)

    def read(self, image: np.ndarray) -> tuple[str, float]:
        results = self.reader.readtext(image, allowlist=ALLOWED, detail=1)
        if not results:
            return "", 0.0
        results.sort(key=lambda item: item[0][0][0])
        text = "".join(item[1] for item in results)
        scores = [float(item[2]) for item in results]
        return text, sum(scores) / len(scores)


class StubOcrEngine:
    """모델 없이 서버 구조를 점검할 때 쓰는 엔진."""

    name = "stub"

    def __init__(self, answer: str = "12가3456") -> None:
        self.answer = answer

    def read(self, image: np.ndarray) -> tuple[str, float]:
        brightness = float(np.mean(image)) / 255.0
        return self.answer, 0.92 if brightness > 0.35 else 0.74


_engine: OcrEngine | None = None


def get_engine(settings: Settings) -> OcrEngine:
    """설정값에 맞는 OCR 엔진을 돌려준다(최초 1회만 생성)."""
    global _engine
    if _engine is None:
        if settings.ocr_engine == "stub":
            _engine = StubOcrEngine()
        else:
            _engine = EasyOcrEngine(settings.language_list)
    return _engine


def reset_engine() -> None:
    """테스트에서 엔진을 교체할 수 있도록 캐시를 비운다."""
    global _engine
    _engine = None


def set_engine(engine: OcrEngine) -> None:
    """테스트용으로 엔진을 직접 주입한다."""
    global _engine
    _engine = engine
