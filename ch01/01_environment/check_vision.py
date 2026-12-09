"""OpenCV와 Ultralytics YOLO가 정상 동작하는지 확인하는 스크립트.

이미지 파일이 전혀 없어도 확인할 수 있도록, NumPy 배열로 가짜 이미지를
직접 만들어 OpenCV 함수에 통과시킨다. YOLO는 모델 가중치 파일이 있을
때만 로딩을 시도하고, 없으면 안내 문구만 출력한다.
"""

from __future__ import annotations

from pathlib import Path

import cv2
import numpy as np

# YOLO 기본 모델 가중치. 최초 1회는 인터넷에서 자동으로 내려받는다.
WEIGHTS = Path("models/yolo11n.pt")


def check_opencv() -> None:
    """메모리상의 이미지로 OpenCV의 기본 연산을 확인한다."""
    image = np.zeros((240, 320, 3), dtype=np.uint8)
    cv2.rectangle(image, (40, 60), (280, 180), (0, 200, 255), thickness=3)
    gray = cv2.cvtColor(image, cv2.COLOR_BGR2GRAY)
    blurred = cv2.GaussianBlur(gray, (5, 5), 0)

    print(f"OpenCV 버전       : {cv2.__version__}")
    print(f"원본 이미지 형태  : {image.shape} (높이, 너비, 채널)")
    print(f"그레이스케일 형태 : {gray.shape} (채널 차원이 사라진다)")
    print(f"블러 평균 밝기    : {float(blurred.mean()):.2f}")


def check_yolo() -> None:
    """Ultralytics YOLO 패키지와 모델 가중치 로딩을 확인한다."""
    try:
        from ultralytics import YOLO
    except ImportError:
        print("Ultralytics 미설치: pip install ultralytics 를 먼저 실행한다.")
        return

    import ultralytics

    print(f"Ultralytics 버전  : {ultralytics.__version__}")

    model = YOLO(str(WEIGHTS) if WEIGHTS.exists() else "yolo11n.pt")
    dummy = np.full((640, 640, 3), 114, dtype=np.uint8)
    results = model.predict(dummy, verbose=False)

    print(f"탐지 클래스 개수  : {len(model.names)}")
    print(f"추론 결과 개수    : {len(results[0].boxes)} (빈 이미지이므로 0에 가깝다)")


def main() -> None:
    print("=" * 62)
    print(" OpenCV / YOLO 동작 점검")
    print("=" * 62)
    check_opencv()
    print("-" * 62)
    check_yolo()


if __name__ == "__main__":
    main()
