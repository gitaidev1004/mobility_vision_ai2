"""주차장 화면에서 차량 영역을 찾는 탐지기.

업무상 필요한 것은 "차량의 사각형 목록" 하나뿐이다. 그 목록을 누가 만들든
뒤쪽 판정 규칙은 달라지지 않는다. 그래서 탐지기를 Protocol 로 정의하고 두
가지 구현을 둔다.

* `YoloVehicleDetector` — 운영에서 쓰는 Ultralytics YOLO11 기반 구현
* `BlobVehicleDetector` — 가중치 파일도 GPU 도 없이 도는 색상·밝기 기반 구현

교재를 따라오는 독자가 YOLO 가중치를 못 구했다고 해서 4.3 이후를 전혀 못
돌리면 곤란하다. 두 번째 구현을 두면 판정 규칙·히스테리시스·집계·불일치
검출을 전부 실습할 수 있고, 가중치가 준비되면 한 줄만 바꿔 끼우면 된다.
"""

from __future__ import annotations

from dataclasses import dataclass
from typing import Protocol

import cv2
import numpy as np

from geometry import Rect


@dataclass(frozen=True)
class VehicleBox:
    """차량 한 대의 탐지 결과."""

    rect: Rect              # (x1, y1, x2, y2)
    confidence: float       # 탐지 신뢰도 0.0 ~ 1.0
    area: float             # 실제 전경 화소 면적(사각형 면적이 아니다)
    source: str = "blob"    # 어느 탐지기가 만들었는가

    def as_dict(self) -> dict[str, object]:
        return {
            "rect": [round(value, 1) for value in self.rect],
            "confidence": round(self.confidence, 4),
            "area": round(self.area, 1),
            "source": self.source,
        }


class VehicleDetector(Protocol):
    """탐지기가 지켜야 할 계약. 구현체는 이 한 메서드만 맞추면 된다."""

    def detect(self, image: np.ndarray) -> list[VehicleBox]:
        ...


@dataclass
class BlobDetectorConfig:
    """배경 차분 기반 탐지기의 임계값."""

    value_tolerance: float = 0.22   # 배경 대비 밝기비가 이만큼 벗어나면 전경
    saturation_tolerance: int = 30  # 배경 대비 채도가 이만큼 달라지면 전경
    shadow_value_hi: float = 0.94   # 그림자는 배경보다 어둡다(비 < 이 값)
    shadow_value_lo: float = 0.22   # 이보다 더 어두우면 그림자가 아니라 물체
    shadow_saturation_tol: int = 26  # 그림자는 채도를 거의 바꾸지 않는다
    shadow_hue_tol: int = 14        # 그림자는 색상을 바꾸지 않는다
    open_kernel: int = 11           # 주차선·번호 글자를 지우는 열림 크기
    close_kernel: int = 17          # 차체 안쪽 경계를 메우는 닫힘 크기
    min_area: int = 1100            # 가장 먼 뱅크의 차량도 이보다는 크다
    max_area: int = 96000           # 가장 가까운 뱅크 주차면의 약 2.4배
    min_fill: float = 0.42          # 덩어리가 외접 사각형을 채우는 최소 비율
    suppress_shadow: bool = False   # 4.3 (8)에서 켜고 끄며 비교한다


class BlobVehicleDetector:
    """배경 이미지와의 차이로 차량 덩어리를 찾는다.

    주차장 카메라는 고정이다. 같은 자리를 늘 같은 각도로 보므로, 차가 한 대도
    없을 때의 화면을 찍어 두면 그 뒤로는 "배경과 달라진 곳"이 곧 차량이다.
    조명 조건마다 배경을 따로 저장하고(주간·야간), 프레임마다 전역 밝기
    이득을 다시 맞춰 카메라 노출 변화를 흡수한다.

    이 방식의 약점이 바로 그림자다. 그림자는 배경과 '달라진 곳'이지만 차는
    아니다. `suppress_shadow` 를 켜면 색상과 채도가 그대로인 채 밝기만 떨어진
    영역을 전경에서 제외한다. 그림자는 빛을 가릴 뿐 물체의 색을 바꾸지 못한다는
    사실이 근거다.
    """

    def __init__(self, config: BlobDetectorConfig | None = None,
                 background: np.ndarray | None = None):
        self.config = config or BlobDetectorConfig()
        self.background = None
        if background is not None:
            self.set_background(background)

    def set_background(self, background: np.ndarray) -> None:
        """빈 주차장 기준 이미지를 등록한다. 카메라마다 한 장씩 둔다."""
        self.background = cv2.cvtColor(background, cv2.COLOR_BGR2HSV)

    def foreground(self, image: np.ndarray) -> np.ndarray:
        """전경 마스크를 만든다. 디버깅 화면에서 그대로 쓴다."""
        if self.background is None:
            raise RuntimeError("배경 이미지를 먼저 등록해야 한다")
        config = self.config
        hsv = cv2.cvtColor(image, cv2.COLOR_BGR2HSV)
        hue, saturation, value = (hsv[:, :, index].astype(np.float32)
                                  for index in range(3))
        hue_bg, saturation_bg, value_bg = (
            self.background[:, :, index].astype(np.float32)
            for index in range(3))

        # 전역 밝기 이득. 카메라 자동 노출이나 조명 밝기가 통째로 달라져도
        # 중앙값으로 맞추면 배경이 다시 1.0 근처에 모인다.
        safe_bg = np.maximum(value_bg, 4.0)
        gain = float(np.median(value / safe_bg))
        gain = gain if gain > 1e-3 else 1.0
        ratio = value / (safe_bg * gain)

        saturation_diff = np.abs(saturation - saturation_bg)
        hue_diff = np.abs(hue - hue_bg)
        hue_diff = np.minimum(hue_diff, 180.0 - hue_diff)

        changed = (np.abs(ratio - 1.0) > config.value_tolerance) | \
                  (saturation_diff > config.saturation_tolerance)

        if config.suppress_shadow:
            shadow = ((ratio < config.shadow_value_hi) &
                      (ratio > config.shadow_value_lo) &
                      (saturation_diff <= config.shadow_saturation_tol) &
                      (hue_diff <= config.shadow_hue_tol))
            changed = changed & ~shadow

        mask = changed.astype(np.uint8) * 255
        opener = cv2.getStructuringElement(
            cv2.MORPH_ELLIPSE, (config.open_kernel, config.open_kernel))
        closer = cv2.getStructuringElement(
            cv2.MORPH_ELLIPSE, (config.close_kernel, config.close_kernel))
        mask = cv2.morphologyEx(mask, cv2.MORPH_OPEN, opener)
        mask = cv2.morphologyEx(mask, cv2.MORPH_CLOSE, closer)
        return mask

    def detect(self, image: np.ndarray) -> list[VehicleBox]:
        """전경 덩어리를 차량 사각형 목록으로 바꾼다."""
        config = self.config
        mask = self.foreground(image)
        count, _, stats, _ = cv2.connectedComponentsWithStats(mask, 8)

        boxes: list[VehicleBox] = []
        for index in range(1, count):
            x, y, width, height, area = stats[index]
            if area < config.min_area or area > config.max_area:
                continue
            # 덩어리가 자기 외접 사각형을 얼마나 채우는가. 차량은 사각형에
            # 가까워 0.5 를 넘지만, 주차선이 이어진 띠는 훨씬 낮다.
            fill = area / float(max(1, width * height))
            if fill < config.min_fill:
                continue
            boxes.append(VehicleBox(
                rect=(float(x), float(y), float(x + width), float(y + height)),
                confidence=round(min(0.98, 0.52 + fill * 0.5), 4),
                area=float(area),
                source="blob",
            ))
        boxes.sort(key=lambda box: -box.area)
        return boxes


class YoloVehicleDetector:
    """Ultralytics YOLO11 로 차량을 탐지한다.

    COCO 로 학습된 기본 가중치는 car(2), motorcycle(3), bus(5), truck(7) 를
    이미 알고 있다. 주차장 차량 탐지는 이 네 종류만 남기면 되므로 별도 학습
    없이도 바로 쓸 수 있고, 주차장 전용 데이터로 미세 조정하는 절차는
    4.3 (4)에서 다룬다.
    """

    VEHICLE_CLASSES = (2, 3, 5, 7)

    def __init__(self, weights: str = "yolo11n.pt", confidence: float = 0.35,
                 image_size: int = 1280):
        self.weights = weights
        self.confidence = confidence
        self.image_size = image_size
        self._model = None

    def _load(self):
        if self._model is None:
            try:
                from ultralytics import YOLO
            except ImportError as error:        # pragma: no cover
                raise RuntimeError(
                    "ultralytics 가 설치돼 있지 않다. 가중치 없이 실습하려면 "
                    "BlobVehicleDetector 를 쓴다.") from error
            self._model = YOLO(self.weights)
        return self._model

    def detect(self, image: np.ndarray) -> list[VehicleBox]:
        model = self._load()
        results = model.predict(image, imgsz=self.image_size,
                                conf=self.confidence, verbose=False)
        boxes: list[VehicleBox] = []
        for result in results:
            for box in result.boxes:
                class_id = int(box.cls[0])
                if class_id not in self.VEHICLE_CLASSES:
                    continue
                x1, y1, x2, y2 = (float(value) for value in box.xyxy[0])
                boxes.append(VehicleBox(
                    rect=(x1, y1, x2, y2),
                    confidence=float(box.conf[0]),
                    area=(x2 - x1) * (y2 - y1),
                    source="yolo",
                ))
        boxes.sort(key=lambda item: -item.area)
        return boxes


def load_detector(name: str = "blob", **kwargs) -> VehicleDetector:
    """이름으로 탐지기를 고른다. 설정 파일의 문자열을 그대로 넘기면 된다."""
    if name == "yolo":
        return YoloVehicleDetector(**kwargs)
    if name == "blob":
        return BlobVehicleDetector(BlobDetectorConfig(**kwargs))
    raise ValueError(f"알 수 없는 탐지기: {name}")
