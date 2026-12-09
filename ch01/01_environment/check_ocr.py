"""OCR 라이브러리 설치와 한글 인식 준비 상태를 확인하는 스크립트.

이 교재는 번호판 영역만 잘라서 인식하는 구조를 사용하므로, OCR 엔진은
'작은 이미지 한 장에서 글자를 읽는 역할'만 담당한다. 여기서는 EasyOCR을
기본 엔진으로 확인하고, PaddleOCR이 설치되어 있으면 함께 점검한다.
"""

from __future__ import annotations

import numpy as np


def check_easyocr() -> bool:
    """EasyOCR 리더를 생성하고 간단한 이미지를 인식시켜 본다."""
    try:
        import easyocr
    except ImportError:
        print("EasyOCR 미설치: pip install easyocr 를 실행한다.")
        return False

    # gpu=False 로 지정하면 CPU만 사용한다. 최초 실행 시 모델을 내려받는다.
    reader = easyocr.Reader(["ko", "en"], gpu=False, verbose=False)

    # 흰 바탕에 검은 글자가 있는 가짜 번호판 이미지를 만든다.
    canvas = np.full((64, 240, 3), 255, dtype=np.uint8)
    import cv2

    cv2.putText(canvas, "12 3456", (16, 46), cv2.FONT_HERSHEY_SIMPLEX,
                1.3, (0, 0, 0), 3, cv2.LINE_AA)

    results = reader.readtext(canvas, detail=1)
    print(f"EasyOCR 인식 결과 : {[text for _, text, _ in results]}")
    print(f"인식 영역 개수    : {len(results)}")
    return True


def check_paddleocr() -> bool:
    """PaddleOCR이 설치되어 있으면 버전만 확인한다(선택 사항)."""
    try:
        import paddleocr
    except ImportError:
        print("PaddleOCR 미설치: 선택 사항이므로 건너뛴다.")
        return False

    print(f"PaddleOCR 버전    : {paddleocr.__version__}")
    return True


def main() -> None:
    print("=" * 62)
    print(" OCR 엔진 점검")
    print("=" * 62)
    ok = check_easyocr()
    print("-" * 62)
    check_paddleocr()
    print("-" * 62)
    print("기본 엔진 준비 완료" if ok else "기본 엔진 설치 필요")


if __name__ == "__main__":
    main()
