"""한 장면에 차량이 여러 대 있을 때의 인식 처리.

입차 차단기 앞에서는 보통 차 한 대만 찍히지만, 주차장 안을 비추는 카메라나
출차 램프의 광각 카메라에는 두세 대가 한꺼번에 들어온다. 이때 흔히 저지르는
실수가 '가장 신뢰도 높은 번호판 하나만 쓰기'다. 그러면 차단기 바로 앞 차량이
아니라 저 멀리 서 있는 차량의 번호로 입차 처리가 되는 일이 생긴다.

이 모듈은 세 가지를 한다.

1. 겹쳐서 잡힌 후보를 하나로 줄인다(비최대 억제).
2. 남은 후보를 '카메라에 가까운 순서'로 세운다. 가까울수록 번호판이 크게
   찍히므로 면적을 기준으로 삼는다.
3. 후보마다 따로 신뢰도 분기를 매긴다. 한 장면 안에서도 어떤 번호판은 자동
   처리할 만하고 어떤 번호판은 확인이 필요하다.
"""

from __future__ import annotations

import argparse
from dataclasses import dataclass

import cv2

from confidence_policy import Decision
from pipeline import PlateResult, RecognitionPipeline


def iou_of(left: tuple[int, int, int, int],
           right: tuple[int, int, int, int]) -> float:
    """두 사각형의 겹침 비율."""
    ix1, iy1 = max(left[0], right[0]), max(left[1], right[1])
    ix2, iy2 = min(left[2], right[2]), min(left[3], right[3])
    inter = max(0, ix2 - ix1) * max(0, iy2 - iy1)
    if inter == 0:
        return 0.0
    area_l = (left[2] - left[0]) * (left[3] - left[1])
    area_r = (right[2] - right[0]) * (right[3] - right[1])
    union = area_l + area_r - inter
    return inter / union if union else 0.0


def suppress(plates: list[PlateResult], threshold: float = 0.3
             ) -> list[PlateResult]:
    """겹쳐 잡힌 후보를 지운다(비최대 억제).

    탐지기는 같은 번호판을 조금씩 다른 사각형으로 여러 번 내놓는다. 종합
    점수가 높은 것부터 채택하고, 이미 채택한 것과 많이 겹치는 후보는 버린다.
    임계값 0.3 은 번호판처럼 작고 촘촘한 대상에 맞춘 값이다. 0.5 로 두면 서로
    다른 차량의 번호판이 같은 것으로 묶이는 일이 생긴다.
    """
    kept: list[PlateResult] = []
    for plate in sorted(plates, key=lambda p: p.score, reverse=True):
        if all(iou_of(plate.box, chosen.box) < threshold for chosen in kept):
            kept.append(plate)
    return kept


@dataclass
class MultiPlateResult:
    """여러 번호판을 담은 결과."""

    plates: list[PlateResult]
    elapsed_ms: float

    @property
    def nearest(self) -> PlateResult | None:
        """카메라에 가장 가까운 번호판. 차단기 제어에 쓸 후보다."""
        return self.plates[0] if self.plates else None

    @property
    def automatic(self) -> list[PlateResult]:
        return [plate for plate in self.plates
                if plate.decision is Decision.AUTO]

    def as_dict(self) -> dict[str, object]:
        return {
            "count": len(self.plates),
            "nearest": self.nearest.plate_number if self.nearest else "",
            "plates": [plate.as_dict() for plate in self.plates],
            "elapsed_ms": round(self.elapsed_ms, 2),
        }


def recognize_multi(pipeline: RecognitionPipeline, image,
                    min_area_ratio: float = 0.0015) -> MultiPlateResult:
    """여러 번호판을 한 번에 인식하고 가까운 순서로 정렬한다.

    너무 작은 번호판은 버린다. 화면 저 끝의 차량까지 읽으려 들면 오인식만
    늘고, 그 번호로 엉뚱한 차량의 주차 세션을 건드릴 위험이 커진다.
    """
    height, width = image.shape[:2]
    scene_area = float(width * height)
    result = pipeline.run(image)

    sized = [plate for plate in result.plates
             if ((plate.box[2] - plate.box[0]) * (plate.box[3] - plate.box[1]))
             / scene_area >= min_area_ratio]
    kept = suppress(sized)
    kept.sort(key=lambda p: (p.box[2] - p.box[0]) * (p.box[3] - p.box[1]),
              reverse=True)
    return MultiPlateResult(plates=kept, elapsed_ms=result.elapsed_ms)


def main() -> int:
    parser = argparse.ArgumentParser(description="다중 번호판 인식")
    parser.add_argument("--image", required=True)
    parser.add_argument("--weights", default="models/plate_yolo11n.pt")
    args = parser.parse_args()

    image = cv2.imread(args.image, cv2.IMREAD_COLOR)
    if image is None:
        print(f"이미지를 읽지 못했다: {args.image}")
        return 1

    from detector import build_detector
    pipeline = RecognitionPipeline(detector=build_detector(args.weights))
    result = recognize_multi(pipeline, image)

    print(f"인식한 번호판 : {len(result.plates)}개  "
          f"({result.elapsed_ms:.1f}ms)")
    print(f"{'순서':<5}{'번호':<12}{'면적':>8}{'탐지':>7}{'인식':>7}  처리")
    for order, plate in enumerate(result.plates, start=1):
        area = (plate.box[2] - plate.box[0]) * (plate.box[3] - plate.box[1])
        label = plate.plate_number or "(판독 실패)"
        print(f"{order:<5}{label:<12}{area:>8}{plate.detect_confidence:>7.2f}"
              f"{plate.ocr_confidence:>7.2f}  {plate.decision.value}")

    nearest = result.nearest
    if nearest is not None:
        print(f"\n차단기 제어 대상 : {nearest.plate_number or '(판독 실패)'} "
              f"({nearest.decision.value})")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
