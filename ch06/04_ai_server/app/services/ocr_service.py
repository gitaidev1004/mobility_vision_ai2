"""설정값에 따라 인식기를 하나 고른다."""

from __future__ import annotations

import logging

from ..config import Settings
from ..vision import PlateOcr, TemplateOcrReader

log = logging.getLogger(__name__)


def build_ocr(settings: Settings) -> PlateOcr:
    if settings.ocr == "easyocr":
        try:
            from ..vision.ocr_reader import EasyOcrReader
            return EasyOcrReader()
        except RuntimeError as error:
            log.warning("EasyOCR 을 올리지 못해 템플릿 인식기로 내려간다: %s", error)
    return TemplateOcrReader()
