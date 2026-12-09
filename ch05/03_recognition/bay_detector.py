"""충전 구역 내 차량 탐지.

번호판 인식과 분리해 판정한다(계약서 설계 원칙 2). 번호판이 안 읽혔다고
구역이 비었다고 보면 안 된다. 번호판이 가려진 차, 뒤를 대고 선 차,
번호판이 더러운 차가 모두 '빈 구역'이 되어 버린다.

구역 점유는 '그 자리에 큰 덩어리가 있는가'만 본다. 번호가 무엇인지는
그다음 문제다. 이 분리 덕분에 "차는 있는데 번호를 모르는" 상태를 기록할
수 있고, 그 상태가 바로 5.7 (4)에서 다루는 미등록·오인식 차량이다.
"""

from __future__ import annotations

from dataclasses import dataclass

import cv2
import numpy as np


@dataclass(frozen=True)
class BayOccupancy:
    """구역 한 곳의 점유 판정 결과."""

    occupied: bool
    fill_ratio: float          # 구역 사각형 중 전경이 차지한 비율
    box: tuple[int, int, int, int] | None
    confidence: float

    def label(self) -> str:
        return "점유" if self.occupied else "비어 있음"


#: 구역 사각형(x1, y1, x2, y2). 카메라를 설치하고 한 번 재어 설정에 넣는다.
DEFAULT_BAY_RECT = (96, 230, 540, 420)


class BayVehicleDetector:
    """배경 대비로 구역 점유를 판정한다.

    배경 차분을 쓰지 않은 이유는 빈 구역 사진을 늘 확보할 수 없기
    때문이다. 충전소는 24시간 돌아가고, '아무도 없는 순간'이 하루에
    몇 번 안 되는 곳도 있다. 그래서 한 장만으로 판단할 수 있는
    방법을 택했다. 구역 안쪽의 밝기 분포가 바닥 한 가지로 설명되는지,
    아니면 두 덩어리로 갈라지는지를 본다.
    """

    def __init__(self, bay_rect: tuple[int, int, int, int] = DEFAULT_BAY_RECT,
                 fill_threshold: float = 0.22) -> None:
        self.bay_rect = bay_rect
        self.fill_threshold = fill_threshold

    def detect(self, image: np.ndarray) -> BayOccupancy:
        x1, y1, x2, y2 = self.bay_rect
        h, w = image.shape[:2]
        x2, y2 = min(x2, w), min(y2, h)
        region = image[y1:y2, x1:x2]
        if region.size == 0:
            return BayOccupancy(False, 0.0, None, 0.0)

        gray = cv2.cvtColor(region, cv2.COLOR_BGR2GRAY)
        gray = cv2.GaussianBlur(gray, (5, 5), 0)

        # 바닥 밝기는 '아래쪽 띠의 평균'으로 잡으면 안 된다. 차체 아래
        # 그림자가 그 띠에 걸쳐 평균을 끌어내리고, 그러면 바닥과 차의
        # 차이가 사라져 야간 영상이 전부 '비어 있음'으로 나온다. 처음
        # 이렇게 만들었다가 야간 47장이 모두 미점유로 나왔다.
        #
        # 구역 안에서 가장 많이 나타나는 밝기를 바닥으로 본다. 차가 아무리
        # 커도 구역의 절반을 넘기지는 않으므로, 최빈값은 언제나 바닥이다.
        hist = cv2.calcHist([gray], [0], None, [64], [0, 256]).ravel()
        floor_level = (float(np.argmax(hist)) + 0.5) * 4.0
        spread = max(7.0, float(np.std(gray)) * 0.45)

        # 바닥 밝기에서 충분히 벗어난 화소를 전경으로 본다.
        diff = np.abs(gray.astype(np.float32) - floor_level)
        mask = (diff > spread).astype(np.uint8) * 255
        kernel = cv2.getStructuringElement(cv2.MORPH_RECT, (9, 9))
        mask = cv2.morphologyEx(mask, cv2.MORPH_CLOSE, kernel)
        mask = cv2.morphologyEx(mask, cv2.MORPH_OPEN, kernel)

        fill = float(mask.mean()) / 255.0
        contours, _ = cv2.findContours(mask, cv2.RETR_EXTERNAL,
                                       cv2.CHAIN_APPROX_SIMPLE)
        box = None
        if contours:
            biggest = max(contours, key=cv2.contourArea)
            bx, by, bw, bh = cv2.boundingRect(biggest)
            box = (x1 + bx, y1 + by, x1 + bx + bw, y1 + by + bh)

        occupied = fill >= self.fill_threshold
        # 임계에서 멀수록 확신이 크다. 임계 바로 옆은 0.5 근처가 된다.
        confidence = min(0.99, 0.5 + abs(fill - self.fill_threshold) * 2.2)
        return BayOccupancy(occupied, round(fill, 4), box,
                            round(confidence, 3))
