"""점유 판정 결과를 원본 이미지 위에 그린다.

숫자 표만 보면 판정이 왜 틀렸는지 알 수 없다. 주차면 다각형과 차량 박스를
겹쳐 그려 보면 "차는 제대로 잡았는데 면 좌표가 틀어졌다"와 "면은 맞는데 차를
못 잡았다"가 한눈에 갈린다. 현장에서 카메라를 조정할 때 가장 먼저 보는 화면이
이것이다.

    python render_overlay.py B1_A_SHADOW_03.png ../data/output/overlay.png
"""

from __future__ import annotations

import os
import sys

import cv2
import numpy as np
from PIL import Image, ImageDraw, ImageFont

import plate_feed
import plate_link
import run_scan
from detect_vehicle import BlobDetectorConfig, BlobVehicleDetector
from geometry import centroid
from occupancy import OccupancyThresholds, SlotState, evaluate_scan, summarize

# BGR. 점유는 붉은 계열, 공실은 녹색, 보류는 노랑, 선 침범은 주황으로 둔다.
STATE_COLOR = {
    SlotState.OCCUPIED: (64, 72, 220),
    SlotState.FREE: (96, 186, 72),
    SlotState.UNCERTAIN: (56, 196, 236),
}
STRADDLE_COLOR = (36, 132, 244)
BOX_COLOR = (238, 196, 72)

# OpenCV 의 putText 는 한글을 그리지 못한다. 차량번호에는 용도 문자(한글)가
# 반드시 들어가므로 번호판 글자만 PIL 로 그린다.
KOREAN_FONT = "/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc"


def _korean(canvas, text: str, origin: tuple[int, int], size: int,
            color: tuple[int, int, int] = (210, 236, 255)) -> "np.ndarray":
    """PIL 로 한글을 그려 OpenCV 배열에 돌려놓는다."""
    try:
        font = ImageFont.truetype(KOREAN_FONT, size)
    except OSError:                                   # pragma: no cover
        cv2.putText(canvas, text, origin, cv2.FONT_HERSHEY_SIMPLEX,
                    size / 24.0, color, 1, cv2.LINE_AA)
        return canvas
    image = Image.fromarray(cv2.cvtColor(canvas, cv2.COLOR_BGR2RGB))
    draw_on = ImageDraw.Draw(image)
    draw_on.text(origin, text, font=font,
                 fill=(color[2], color[1], color[0]),
                 stroke_width=3, stroke_fill=(16, 18, 22))
    canvas[:] = cv2.cvtColor(np.array(image), cv2.COLOR_RGB2BGR)
    return canvas


def draw(image, shapes, readings, boxes, occupants) -> "np.ndarray":
    """원본 위에 반투명 면 색과 차량 박스를 올린다."""
    canvas = image.copy()
    overlay = image.copy()
    occupant_by_code = {item.slot_code: item for item in occupants}

    for shape, reading in zip(shapes, readings):
        points = np.array([[int(x), int(y)] for x, y in shape.polygon],
                          dtype=np.int32)
        color = STRADDLE_COLOR if reading.straddling \
            else STATE_COLOR[reading.state]
        cv2.fillPoly(overlay, [points], color)
    # 채움은 30% 만 섞어 원본의 차량이 그대로 보이게 한다.
    cv2.addWeighted(overlay, 0.30, canvas, 0.70, 0, canvas)

    for shape, reading in zip(shapes, readings):
        points = np.array([[int(x), int(y)] for x, y in shape.polygon],
                          dtype=np.int32)
        color = STRADDLE_COLOR if reading.straddling \
            else STATE_COLOR[reading.state]
        cv2.polylines(canvas, [points], True, color, 2, cv2.LINE_AA)
        cx, cy = centroid(shape.polygon)
        number = shape.slot_code.split("-")[-1]
        far = cy < 300
        scale = 0.42 if far else 0.56
        occupant = occupant_by_code.get(shape.slot_code)
        label = f"{number} {reading.effective_ioa:.2f}"
        _text(canvas, label, (int(cx) - (34 if not far else 26),
                              int(cy) - (10 if far else 16)), scale)
        if occupant and occupant.plate_number:
            _korean(canvas, occupant.plate_number,
                    (int(cx) - (40 if not far else 30),
                     int(cy) + (2 if far else 6)), 16 if far else 20)

    for box in boxes:
        x1, y1, x2, y2 = (int(value) for value in box.rect)
        cv2.rectangle(canvas, (x1, y1), (x2, y2), BOX_COLOR, 2, cv2.LINE_AA)
        _text(canvas, f"car {box.confidence:.2f}", (x1 + 3, y1 - 6), 0.42,
              BOX_COLOR)
    return canvas


def _text(canvas, text: str, origin: tuple[int, int], scale: float,
          color: tuple[int, int, int] = (255, 255, 255)) -> None:
    """어두운 테두리를 먼저 그려 어느 배경에서도 읽히게 한다."""
    cv2.putText(canvas, text, origin, cv2.FONT_HERSHEY_SIMPLEX, scale,
                (16, 18, 22), 4, cv2.LINE_AA)
    cv2.putText(canvas, text, origin, cv2.FONT_HERSHEY_SIMPLEX, scale,
                color, 1, cv2.LINE_AA)


def banner(canvas, lines: list[str]) -> "np.ndarray":
    """왼쪽 위에 판정 요약을 적는다."""
    height = 20 * len(lines) + 14
    panel = canvas[8:8 + height, 8:470].copy()
    panel[:] = (24, 26, 30)
    cv2.addWeighted(panel, 0.80, canvas[8:8 + height, 8:470], 0.20, 0,
                    canvas[8:8 + height, 8:470])
    for index, line in enumerate(lines):
        _text(canvas, line, (18, 30 + index * 20), 0.48)
    return canvas


def build(image_name: str, out_path: str) -> dict[str, int]:
    record, zone, image, background = run_scan.load(image_name)
    shapes = zone.slots()
    detector = BlobVehicleDetector(BlobDetectorConfig(suppress_shadow=True),
                                   background)
    boxes = detector.detect(image)
    readings = evaluate_scan(shapes, [box.rect for box in boxes],
                             OccupancyThresholds())
    occupants = plate_link.link(shapes, readings,
                                plate_feed.feed(zone, record))
    counts = summarize(readings)

    canvas = draw(image, shapes, readings, boxes, occupants)
    banner(canvas, [
        f"{record['camera_id']}  {record['floor_label']} "
        f"{record['zone_code']}  {record['condition']}",
        f"occupied {counts['occupied']} / free {counts['free']} / "
        f"uncertain {counts['uncertain']}",
        f"vehicles {len(boxes)}   IoA>=0.55 occupied, <=0.20 free",
    ])
    os.makedirs(os.path.dirname(os.path.abspath(out_path)), exist_ok=True)
    cv2.imwrite(out_path, canvas)
    return counts


if __name__ == "__main__":
    name = sys.argv[1] if len(sys.argv) > 1 else "B1_A_SHADOW_03.png"
    target = sys.argv[2] if len(sys.argv) > 2 \
        else os.path.join(run_scan.DATA, "output", "overlay.png")
    result = build(name, target)
    print(f"{name} → {target}")
    print(f"점유 {result['occupied']} · 공실 {result['free']} · "
          f"보류 {result['uncertain']} · 선침범 {result['straddling']}")
