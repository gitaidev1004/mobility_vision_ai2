"""번호판 인식 결과를 공급하는 대역(代役) 모듈.

번호판 탐지와 OCR 은 1장에서 이미 만들었고, 이 장의 주제가 아니다. 그런데
4.3 (10)의 결합 규칙을 시험하려면 인식 결과가 어쨌든 들어와야 한다. 그래서
이 모듈은 합성 이미지의 정답을 바탕으로 1장 파이프라인이 돌려줄 법한 결과를
만들어 준다.

**이 모듈이 만드는 것은 인식 결과이지 점유 판정이 아니다.** 점유는 앞 단계에서
이미 끝났고, 여기서 만든 번호는 그 위에 얹힐 뿐이다. 운영에서는 이 모듈 자리에
1장의 `detect_plate.py` + `ocr_plate.py` 가 들어간다.

현실을 닮게 하려고 세 가지 열화를 넣었다.

* 일부 차량은 번호판이 아예 안 잡힌다(앞 차에 가림, 후면 주차, 오염)
* 일부는 잡히지만 글자 신뢰도가 낮다
* 일부는 OCR 이 숫자 자리를 알파벳으로 흘린다

세 가지 모두 현장에서 실제로 일어나는 일이고, 4.5 (8)의 불일치 검출이
존재하는 이유이기도 하다.
"""

from __future__ import annotations

import random

import homography
from plate_link import PlateDetection

HANGUL = "가나다라마거너더러머버서어저고노도로모보소오조구누두루무부수우주"
# OCR 이 숫자를 알파벳으로 흘리는 대표 사례. 1장 plate_rules 가 되돌린다.
OCR_SLIPS = {"0": "O", "1": "I", "5": "S", "8": "B", "6": "G"}

MISS_RATE = 0.18        # 번호판이 아예 안 잡히는 비율
LOW_OCR_RATE = 0.14     # 글자 신뢰도가 낮은 비율
SLIP_RATE = 0.10        # 숫자 자리에 알파벳이 섞이는 비율


def plate_for(slot_code: str, rng: random.Random) -> str:
    """주차면 번호를 씨앗 삼아 그 면의 차량번호를 정한다.

    같은 면에 같은 차가 서 있어야 프레임을 여러 장 돌려도 번호가 흔들리지
    않는다. 실제 운영에서는 입차 기록이 그 역할을 한다.
    """
    seed = sum(ord(ch) * (index + 7) for index, ch in enumerate(slot_code))
    local = random.Random(seed)
    return (f"{local.randrange(10, 100):02d}"
            f"{HANGUL[local.randrange(len(HANGUL))]}"
            f"{local.randrange(1000, 10000):04d}")


def _plate_rect(zone, vehicle) -> tuple[float, float, float, float]:
    """차량 바닥 네 점에서 번호판이 붙을 앞면 위치를 구한다."""
    ground = [(point[0], point[1]) for point in vehicle["ground"]]
    front = [ground[0], ground[1]]
    body_x = sum(point[0] for point in ground) / 4.0
    body_y = sum(point[1] for point in ground) / 4.0
    center_x = (front[0][0] + front[1][0]) / 2.0
    center_y = (front[0][1] + front[1][1]) / 2.0
    # 번호판은 앞 범퍼에 붙지만, 밴처럼 주차면보다 긴 차는 범퍼가 선 밖으로
    # 나간다. 차체 안쪽으로 0.40 m 당겨 번호판이 차 위에 놓이게 한다.
    center_x += (body_x - center_x) * 0.18
    center_y += (body_y - center_y) * 0.18 + 0.22
    half = 0.26
    corners = [(center_x - half, center_y - 0.12),
               (center_x + half, center_y - 0.12),
               (center_x + half, center_y + 0.12),
               (center_x - half, center_y + 0.12)]
    screen = homography.project_polygon(zone.coefficients, corners)
    xs = [point[0] for point in screen]
    ys = [point[1] for point in screen]
    return (min(xs), min(ys), max(xs), max(ys))


def feed(zone, record: dict, seed: int = 0) -> list[PlateDetection]:
    """한 프레임 분량의 번호판 인식 결과를 만든다."""
    rng = random.Random(seed or record.get("seed", 0))
    detections: list[PlateDetection] = []
    for vehicle in record["vehicles"]:
        if rng.random() < MISS_RATE:
            continue                      # 앞 차에 가려 번호판이 안 보인다
        text = plate_for(vehicle["slot_code"], rng)
        detect_confidence = round(rng.uniform(0.62, 0.95), 3)
        ocr_confidence = round(rng.uniform(0.82, 0.97), 3)
        if rng.random() < LOW_OCR_RATE:
            ocr_confidence = round(rng.uniform(0.38, 0.62), 3)
        if rng.random() < SLIP_RATE:
            position = rng.randrange(len(text))
            character = text[position]
            if character in OCR_SLIPS:
                text = (text[:position] + OCR_SLIPS[character]
                        + text[position + 1:])
        detections.append(PlateDetection(
            rect=_plate_rect(zone, vehicle),
            text=text,
            detect_confidence=detect_confidence,
            ocr_confidence=ocr_confidence,
        ))
    return detections
