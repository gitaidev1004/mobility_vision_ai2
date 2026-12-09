"""번호판 영역 탐지기.

1장에서 만든 탐지기를 2장의 평가 체계에 맞게 다시 정리했다. 바뀐 점은 두
가지다.

첫째, 탐지기를 고르는 책임을 `build_detector` 한곳으로 모았다. 학습된 YOLO
가중치가 있으면 그것을 쓰고, 없으면 규칙 기반 탐지기로 내려앉는다. 교재 실습
환경에서 가중치를 내려받지 못해도 2.3 절 이후의 모든 스크립트가 끝까지 돌아야
하기 때문이다.

둘째, `PlateDetector` 를 Protocol 로 선언해 두 탐지기가 구조적으로만 같으면
서로 바꿔 끼울 수 있게 했다. 상속 관계를 만들지 않았으므로 `YoloPlateDetector`
는 ultralytics 가 설치되지 않은 환경에서도 임포트 자체는 성공한다.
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
    """탐지된 번호판 후보 하나. 좌표는 원본 이미지 기준 픽셀이다."""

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
            confidence=self.confidence,
            label=self.label,
        )

    def iou(self, other: tuple[int, int, int, int]) -> float:
        """정답 사각형과의 겹침 비율(IoU)을 계산한다."""
        gx1, gy1, gx2, gy2 = other
        ix1, iy1 = max(self.x1, gx1), max(self.y1, gy1)
        ix2, iy2 = min(self.x2, gx2), min(self.y2, gy2)
        inter = max(0, ix2 - ix1) * max(0, iy2 - iy1)
        if inter == 0:
            return 0.0
        union = self.area + (gx2 - gx1) * (gy2 - gy1) - inter
        return inter / union if union else 0.0

    def as_dict(self) -> dict[str, object]:
        return {
            "x1": self.x1, "y1": self.y1, "x2": self.x2, "y2": self.y2,
            "confidence": round(self.confidence, 4),
            "label": self.label,
        }


class PlateDetector(Protocol):
    """탐지기가 지켜야 할 규약. detect 한 개만 요구한다."""

    def detect(self, image: np.ndarray) -> list[Detection]:
        ...


class YoloPlateDetector:
    """2.4 절에서 학습한 YOLO11 가중치로 번호판을 탐지한다."""

    def __init__(self, weights: str | Path, conf: float = 0.25,
                 max_det: int = 8) -> None:
        # 지연 임포트. ultralytics 가 없는 환경에서도 이 모듈은 임포트된다.
        from ultralytics import YOLO

        self.model = YOLO(str(weights))
        self.conf = conf
        self.max_det = max_det

    def detect(self, image: np.ndarray) -> list[Detection]:
        results = self.model.predict(image, conf=self.conf, verbose=False,
                                     max_det=self.max_det)
        detections: list[Detection] = []
        for box in results[0].boxes:
            x1, y1, x2, y2 = (int(value) for value in box.xyxy[0].tolist())
            class_id = int(box.cls[0])
            detections.append(Detection(
                x1=x1, y1=y1, x2=x2, y2=y2,
                confidence=float(box.conf[0]),
                label=self.model.names.get(class_id, str(class_id)),
            ))
        return sorted(detections, key=lambda d: d.confidence, reverse=True)


class EdgePlateDetector:
    """가로 방향 밝기 변화로 번호판 후보를 찾는 규칙 기반 탐지기.

    번호판은 '글자가 가로로 촘촘히 박힌 긴 사각형'이다. Sobel 의 x 방향
    미분으로 세로 획을 강조하고, 가로로 긴 커널로 닫기 연산을 하면 글자들이
    하나의 덩어리로 뭉친다. 그 덩어리의 가로세로 비율과 면적비로 번호판을
    고른다.

    커널 크기 (25, 9) 는 실험으로 정했다. 가로 폭이 15 이하면 글자 사이가
    붙지 않아 글자마다 따로 잡히고, 35 이상이면 전조등까지 번호판과 한
    덩어리가 된다.
    """

    def __init__(self, min_ratio: float = 2.0, max_ratio: float = 6.5,
                 min_area_ratio: float = 0.002, top_k: int = 5) -> None:
        self.min_ratio = min_ratio
        self.max_ratio = max_ratio
        self.min_area_ratio = min_area_ratio
        self.top_k = top_k

    def detect(self, image: np.ndarray) -> list[Detection]:
        height, width = image.shape[:2]
        gray = cv2.cvtColor(image, cv2.COLOR_BGR2GRAY)
        # 양방향 필터는 경계를 살리면서 잡음만 줄인다. 야간 이미지의 센서
        # 잡음이 그대로 남으면 닫기 연산 뒤에 쓰레기 덩어리가 잔뜩 생긴다.
        gray = cv2.bilateralFilter(gray, 9, 60, 60)

        gradient = cv2.Sobel(gray, cv2.CV_8U, 1, 0, ksize=3)
        _, binary = cv2.threshold(gradient, 0, 255,
                                  cv2.THRESH_BINARY + cv2.THRESH_OTSU)
        kernel = cv2.getStructuringElement(cv2.MORPH_RECT, (25, 9))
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
            if not (self.min_ratio <= ratio <= self.max_ratio):
                continue
            if area_ratio < self.min_area_ratio:
                continue

            region = gray[y:y + h, x:x + w]
            brightness = float(region.mean()) / 255.0
            score = min(0.99, 0.35 + 0.5 * brightness
                        + 0.15 * min(area_ratio * 40, 1.0))
            candidates.append(Detection(x, y, x + w, y + h, score, "plate"))

        candidates.sort(key=lambda d: (d.confidence, d.area), reverse=True)
        return candidates[:self.top_k]


def draw_detections(image: np.ndarray, detections: list[Detection],
                    truth: tuple[int, int, int, int] | None = None) -> np.ndarray:
    """탐지 결과(와 있으면 정답 사각형)를 원본 위에 그린다."""
    canvas = image.copy()
    if truth is not None:
        cv2.rectangle(canvas, (truth[0], truth[1]), (truth[2], truth[3]),
                      (255, 255, 255), 1)
    for rank, det in enumerate(detections, start=1):
        color = (0, 220, 60) if rank == 1 else (0, 160, 255)
        cv2.rectangle(canvas, (det.x1, det.y1), (det.x2, det.y2), color, 2)
        caption = f"#{rank} {det.confidence:.2f}"
        text_y = det.y1 - 8 if det.y1 > 20 else det.y2 + 20
        cv2.putText(canvas, caption, (det.x1, text_y),
                    cv2.FONT_HERSHEY_SIMPLEX, 0.5, color, 2, cv2.LINE_AA)
    return canvas


def build_detector(weights: str | None = None, quiet: bool = False) -> PlateDetector:
    """가중치가 있으면 YOLO, 없으면 규칙 기반 탐지기를 돌려준다."""
    if weights and Path(weights).exists():
        if not quiet:
            print(f"탐지기 : YoloPlateDetector ({weights})")
        return YoloPlateDetector(weights)
    if not quiet:
        print("탐지기 : EdgePlateDetector (가중치 없음 — 규칙 기반 대체)")
    return EdgePlateDetector()


def main() -> int:
    parser = argparse.ArgumentParser(description="번호판 영역 탐지")
    parser.add_argument("--image", required=True)
    parser.add_argument("--weights", default="models/plate_yolo11n.pt")
    parser.add_argument("--out", default="data/output/detect")
    args = parser.parse_args()

    image = cv2.imread(args.image, cv2.IMREAD_COLOR)
    if image is None:
        print(f"이미지를 읽지 못했다: {args.image}")
        return 1

    detector = build_detector(args.weights)
    detections = [d.clip(image.shape[1], image.shape[0])
                  for d in detector.detect(image)]

    print(f"탐지 개수 : {len(detections)}")
    for rank, det in enumerate(detections, start=1):
        print(f"  #{rank} ({det.x1},{det.y1})-({det.x2},{det.y2}) "
              f"ratio={det.aspect_ratio:.2f} conf={det.confidence:.3f}")

    out_dir = Path(args.out)
    out_dir.mkdir(parents=True, exist_ok=True)
    out_path = out_dir / f"{Path(args.image).stem}_detected.jpg"
    cv2.imwrite(str(out_path), draw_detections(image, detections))
    print(f"결과 이미지 : {out_path}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
