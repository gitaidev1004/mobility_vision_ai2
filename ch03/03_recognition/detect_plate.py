"""아파트 출입구 영상에서 번호판 영역을 찾는 탐지 모듈.

1장에서 만든 두 갈래 구조를 그대로 가져온다.

- YoloPlateDetector : 학습된 YOLO11 가중치를 쓰는 기본 탐지기
- EdgePlateDetector : 가중치가 없어도 도는 규칙 기반 대체 탐지기

둘 다 detect(image) -> list[Detection] 이라는 같은 규약(Protocol)을
지키므로 업무 코드를 고치지 않고 갈아 끼울 수 있다.

3장에서 달라진 점은 하나다. 출입구에는 번호판과 생김새가 비슷한
물체가 하나 더 있다. 차단기 가로봉이다. 흰 바탕에 가로로 길고 밝아서
'밝은 가로 사각형'이라는 조건만으로는 번호판과 구별되지 않는다.
그래서 가로세로 비율 상한과 세로 위치 가중치를 함께 쓴다.
"""

from __future__ import annotations

import argparse
from dataclasses import dataclass
from pathlib import Path
from typing import Protocol

import cv2
import numpy as np


@dataclass(frozen=True)
class Detection:
    """탐지된 영역 하나. 좌표는 원본 이미지 기준 픽셀 값이다."""

    x1: int
    y1: int
    x2: int
    y2: int
    confidence: float
    label: str = "plate"

    @property
    def width(self) -> int:
        return self.x2 - self.x1

    @property
    def height(self) -> int:
        return self.y2 - self.y1

    @property
    def area(self) -> int:
        return max(0, self.width) * max(0, self.height)

    @property
    def aspect_ratio(self) -> float:
        return self.width / self.height if self.height else 0.0

    def clip(self, image_width: int, image_height: int) -> "Detection":
        """이미지 밖으로 나간 좌표를 경계 안으로 끌어온다."""
        return Detection(
            x1=max(0, min(self.x1, image_width - 1)),
            y1=max(0, min(self.y1, image_height - 1)),
            x2=max(0, min(self.x2, image_width)),
            y2=max(0, min(self.y2, image_height)),
            confidence=self.confidence, label=self.label)

    def as_dict(self) -> dict[str, object]:
        return {"x1": self.x1, "y1": self.y1, "x2": self.x2, "y2": self.y2,
                "confidence": round(self.confidence, 4), "label": self.label}


class PlateDetector(Protocol):
    """탐지기가 지켜야 할 공통 규약."""

    def detect(self, image: np.ndarray) -> list[Detection]:
        ...


class YoloPlateDetector:
    """Ultralytics YOLO11 가중치로 번호판을 탐지한다."""

    def __init__(self, weights: str | Path, conf: float = 0.25) -> None:
        from ultralytics import YOLO  # 지연 임포트: 없을 때도 모듈은 읽힌다

        self.model = YOLO(str(weights))
        self.conf = conf

    def detect(self, image: np.ndarray) -> list[Detection]:
        results = self.model.predict(image, conf=self.conf, verbose=False)
        detections: list[Detection] = []
        for box in results[0].boxes:
            x1, y1, x2, y2 = (int(v) for v in box.xyxy[0].tolist())
            class_id = int(box.cls[0])
            detections.append(Detection(
                x1=x1, y1=y1, x2=x2, y2=y2, confidence=float(box.conf[0]),
                label=self.model.names.get(class_id, str(class_id))))
        return sorted(detections, key=lambda d: d.confidence, reverse=True)


class EdgePlateDetector:
    """윤곽선과 사각형 비율로 번호판 후보를 찾는 대체 탐지기.

    가로 방향 밝기 변화가 몰린 덩어리를 찾은 뒤, 번호판이 가질 만한
    모양인지 세 가지로 거른다. 비율, 면적, 그리고 세로 위치다.
    차량 번호판은 화면 아래쪽 절반에 붙어 있고, 차단기 가로봉은
    위쪽에 걸쳐 있으므로 세로 위치만 보아도 상당수가 걸러진다.
    """

    def __init__(self, min_ratio: float = 2.2, max_ratio: float = 6.5,
                 min_area_ratio: float = 0.004, roi_top: float = 0.35) -> None:
        self.min_ratio = min_ratio
        self.max_ratio = max_ratio
        self.min_area_ratio = min_area_ratio
        self.roi_top = roi_top

    def detect(self, image: np.ndarray) -> list[Detection]:
        height, width = image.shape[:2]
        gray = cv2.cvtColor(image, cv2.COLOR_BGR2GRAY)
        gray = cv2.bilateralFilter(gray, 9, 60, 60)

        gradient = cv2.Sobel(gray, cv2.CV_8U, 1, 0, ksize=3)
        _, binary = cv2.threshold(gradient, 0, 255,
                                  cv2.THRESH_BINARY + cv2.THRESH_OTSU)
        kernel = cv2.getStructuringElement(cv2.MORPH_RECT, (23, 9))
        closed = cv2.morphologyEx(binary, cv2.MORPH_CLOSE, kernel)

        contours, _ = cv2.findContours(closed, cv2.RETR_EXTERNAL,
                                       cv2.CHAIN_APPROX_SIMPLE)
        candidates: list[Detection] = []
        for contour in contours:
            x, y, w, h = cv2.boundingRect(contour)
            if h == 0:
                continue
            ratio = w / h
            area_ratio = (w * h) / (width * height)
            center_y = (y + h / 2) / height
            if not (self.min_ratio <= ratio <= self.max_ratio):
                continue
            if area_ratio < self.min_area_ratio:
                continue
            if center_y < self.roi_top:
                continue

            region = gray[y:y + h, x:x + w]
            brightness = float(region.mean()) / 255.0
            # 글자가 있는 영역은 밝기 편차가 크다. 단색 가로봉과 갈리는 지점이다.
            spread = min(1.0, float(region.std()) / 70.0)
            score = 0.30 + 0.28 * brightness + 0.30 * spread \
                + 0.12 * min(area_ratio * 30, 1.0)
            candidates.append(Detection(x, y, x + w, y + h,
                                        min(0.99, score), "plate"))

        candidates.sort(key=lambda d: (d.confidence, d.area), reverse=True)
        return candidates[:5]


def draw_detections(image: np.ndarray, detections: list[Detection]) -> np.ndarray:
    """탐지 결과를 원본 위에 그려 확인용 이미지를 만든다."""
    canvas = image.copy()
    for rank, det in enumerate(detections, start=1):
        color = (0, 220, 60) if rank == 1 else (0, 160, 255)
        cv2.rectangle(canvas, (det.x1, det.y1), (det.x2, det.y2), color, 2)
        caption = f"#{rank} {det.label} {det.confidence:.2f}"
        text_y = det.y1 - 8 if det.y1 > 20 else det.y2 + 20
        cv2.putText(canvas, caption, (det.x1, text_y),
                    cv2.FONT_HERSHEY_SIMPLEX, 0.55, color, 2, cv2.LINE_AA)
    return canvas


def build_detector(weights: str | None) -> PlateDetector:
    """가중치 파일이 있으면 YOLO를, 없으면 규칙 기반 탐지기를 돌려준다."""
    if weights and Path(weights).exists():
        print(f"탐지기: YoloPlateDetector ({weights})")
        return YoloPlateDetector(weights)
    print("탐지기: EdgePlateDetector (가중치 없음 - 규칙 기반으로 대체)")
    return EdgePlateDetector()


def main() -> int:
    parser = argparse.ArgumentParser(description="출입구 번호판 영역 탐지")
    parser.add_argument("--image", required=True)
    parser.add_argument("--weights", default="models/plate_yolo.pt")
    parser.add_argument("--out", default="data/output/detect")
    args = parser.parse_args()

    image = cv2.imread(args.image, cv2.IMREAD_COLOR)
    if image is None:
        print(f"이미지를 읽지 못했다: {args.image}")
        return 1

    detector = build_detector(args.weights)
    detections = [d.clip(image.shape[1], image.shape[0])
                  for d in detector.detect(image)]
    print(f"탐지 개수: {len(detections)}")
    for rank, det in enumerate(detections, start=1):
        print(f"  #{rank} ({det.x1},{det.y1})-({det.x2},{det.y2}) "
              f"w={det.width} h={det.height} ratio={det.aspect_ratio:.2f} "
              f"conf={det.confidence:.3f}")

    out_dir = Path(args.out)
    out_dir.mkdir(parents=True, exist_ok=True)
    out_path = out_dir / f"{Path(args.image).stem}_detected.jpg"
    cv2.imwrite(str(out_path), draw_detections(image, detections))
    print(f"결과 이미지: {out_path}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
