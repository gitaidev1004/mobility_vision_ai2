"""추론 시간과 처리량을 측정하는 성능 측정 스크립트.

실시간 주차 관제는 "정확한가" 만큼 "제때 끝나는가"가 중요하다.
이 스크립트는 단계별 소요 시간을 나눠 측정하여 어디가 병목인지 보여 준다.

사용 예:
    python 03_detect_ocr/benchmark.py --dir data/samples --repeat 3 --engine stub
"""

from __future__ import annotations

import argparse
import statistics
import sys
import time
from pathlib import Path

import cv2

sys.path.insert(0, str(Path(__file__).resolve().parent))
sys.path.insert(0, str(Path(__file__).resolve().parent.parent / "02_image_basics"))

from crop_plate import crop_for_ocr  # noqa: E402
from detect_plate import build_detector  # noqa: E402
from ocr_plate import build_engine  # noqa: E402
from preprocess import prepare_plate  # noqa: E402


def measure(callable_fn) -> tuple[object, float]:
    """함수를 실행하고 (결과, 소요 시간 ms)를 돌려준다."""
    started = time.perf_counter()
    value = callable_fn()
    return value, (time.perf_counter() - started) * 1000


def summarize(title: str, samples: list[float]) -> None:
    """측정값 목록의 통계를 한 줄로 출력한다."""
    if not samples:
        print(f"{title:<16}: 측정값 없음")
        return
    average = statistics.mean(samples)
    median = statistics.median(samples)
    worst = max(samples)
    print(f"{title:<16}: 평균 {average:7.2f} ms | 중앙값 {median:7.2f} ms "
          f"| 최대 {worst:7.2f} ms")


def main() -> int:
    parser = argparse.ArgumentParser(description="추론 성능 측정")
    parser.add_argument("--dir", default="data/samples", help="이미지 디렉터리")
    parser.add_argument("--weights", default="models/plate_yolo.pt")
    parser.add_argument("--engine", default="stub", choices=["easyocr", "stub"])
    parser.add_argument("--repeat", type=int, default=3, help="반복 횟수")
    args = parser.parse_args()

    images = sorted(Path(args.dir).glob("*.jpg"))
    if not images:
        print(f"이미지를 찾지 못했다: {args.dir}")
        return 1

    detector = build_detector(args.weights)
    engine = build_engine(args.engine, "12가3456")

    read_ms: list[float] = []
    detect_ms: list[float] = []
    crop_ms: list[float] = []
    ocr_ms: list[float] = []
    total_ms: list[float] = []
    found = 0

    print(f"대상 이미지 {len(images)}장 x {args.repeat}회 반복")
    print("-" * 72)

    for _ in range(args.repeat):
        for path in images:
            started = time.perf_counter()

            image, elapsed = measure(lambda: cv2.imread(str(path)))
            read_ms.append(elapsed)
            if image is None:
                continue

            detections, elapsed = measure(lambda: detector.detect(image))
            detect_ms.append(elapsed)
            if not detections:
                total_ms.append((time.perf_counter() - started) * 1000)
                continue
            found += 1

            best = detections[0]
            (_, ocr_input), elapsed = measure(
                lambda: crop_for_ocr(image, best))
            crop_ms.append(elapsed)

            _, elapsed = measure(lambda: engine.read(ocr_input))
            ocr_ms.append(elapsed)

            total_ms.append((time.perf_counter() - started) * 1000)

    summarize("이미지 읽기", read_ms)
    summarize("번호판 탐지", detect_ms)
    summarize("자르기+전처리", crop_ms)
    summarize("문자 인식", ocr_ms)
    print("-" * 72)
    summarize("전체 파이프라인", total_ms)

    attempts = len(images) * args.repeat
    throughput = 1000 / statistics.mean(total_ms) if total_ms else 0
    print("-" * 72)
    print(f"탐지 성공률      : {found}/{attempts} "
          f"({found / attempts * 100:.1f}%)")
    print(f"초당 처리량      : 약 {throughput:.1f} 장/초 (단일 프로세스 기준)")
    print("카메라 1대가 2초에 1장을 보낸다면 이 값의 절반 이하를 권장한다.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
