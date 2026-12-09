"""렌터카 인수·반납 합성 이미지 생성기.

실제 렌터카 영업소의 인수 사진은 두 가지 환경에서 찍힌다. 하나는 지하
주차장(실내, 조명 고르지만 어둡다), 다른 하나는 영업소 앞 야외 주차장
(주간은 역광, 야간은 가로등 하나)이다. 두 환경을 조건으로 나누어 만든다.

촬영 계획표(capture_plan.py)대로 생성하므로, 예약 번호와 실제 차량번호가
다른 이미지가 섞여 들어간다. 정답은 ground_truth.csv 에 따로 적는다.

사용 예:
    python 01_dataset/sample_maker.py --out data/samples
    python 01_dataset/sample_maker.py --out data/samples --only c01
"""

from __future__ import annotations

import argparse
import csv
import random
from dataclasses import asdict
from pathlib import Path

import cv2
import numpy as np
from PIL import Image, ImageDraw, ImageFont

from capture_plan import Capture, Condition, build_plan, condition_of
from fleet import by_plate

FONT_CANDIDATES = [
    "C:/Windows/Fonts/malgun.ttf",
    "/usr/share/fonts/truetype/nanum/NanumGothicBold.ttf",
    "/usr/share/fonts/opentype/noto/NotoSansCJK-Bold.ttc",
    "/System/Library/Fonts/AppleSDGothicNeo.ttc",
]

PLATE_W, PLATE_H = 380, 92
SCENE_W, SCENE_H = 720, 540


def find_font(size: int) -> ImageFont.FreeTypeFont:
    """한글 글꼴을 찾는다. 글꼴이 없으면 번호판을 그릴 수 없으므로 바로 멈춘다."""
    for path in FONT_CANDIDATES:
        if Path(path).exists():
            return ImageFont.truetype(path, size)
    raise FileNotFoundError("한글 글꼴을 찾지 못했다. FONT_CANDIDATES 를 수정한다.")


def draw_plate(number: str) -> np.ndarray:
    """흰 바탕 번호판을 그린다. 글자 사이를 넉넉히 띄워 분할을 쉽게 한다."""
    canvas = Image.new("RGB", (PLATE_W, PLATE_H), (247, 247, 242))
    draw = ImageDraw.Draw(canvas)
    draw.rectangle([(4, 4), (PLATE_W - 5, PLATE_H - 5)], outline=(22, 22, 22), width=5)

    font = find_font(int(PLATE_H * 0.60))
    widths = [draw.textbbox((0, 0), char, font=font)[2] for char in number]
    gap = 15
    total = sum(widths) + gap * (len(number) - 1)
    cursor = (PLATE_W - total) // 2
    for char, width in zip(number, widths):
        draw.text((cursor, PLATE_H * 0.17), char, font=font, fill=(18, 18, 18))
        cursor += width + gap
    return cv2.cvtColor(np.array(canvas), cv2.COLOR_RGB2BGR)


def draw_indoor(scene: np.ndarray) -> None:
    """지하 주차장 배경. 기둥과 주차면 선을 그린다."""
    scene[:, :] = (72, 70, 68)
    cv2.rectangle(scene, (0, 0), (SCENE_W, 180), (96, 94, 92), -1)
    cv2.rectangle(scene, (40, 0), (110, 420), (120, 118, 114), -1)   # 기둥
    cv2.rectangle(scene, (610, 0), (680, 420), (120, 118, 114), -1)
    for x in (150, 360, 570):
        cv2.line(scene, (x, 430), (x - 40, SCENE_H), (205, 205, 200), 4)
    cv2.circle(scene, (360, 40), 26, (230, 230, 210), -1)            # 천장 조명


def draw_outdoor(scene: np.ndarray) -> None:
    """야외 주차장 배경. 하늘과 아스팔트, 건물 윤곽을 둔다."""
    for y in range(240):
        value = 150 + int(70 * (1 - y / 240))
        scene[y, :] = (value, value - 10, value - 25)
    cv2.rectangle(scene, (0, 240), (SCENE_W, SCENE_H), (84, 84, 86), -1)
    cv2.rectangle(scene, (0, 150), (210, 240), (120, 118, 112), -1)  # 건물
    cv2.rectangle(scene, (520, 120), (720, 240), (110, 108, 104), -1)
    for x in (120, 330, 540):
        cv2.line(scene, (x, 450), (x - 50, SCENE_H), (215, 215, 210), 4)


def compose_vehicle(plate: np.ndarray, condition: Condition,
                    body_color: tuple[int, int, int]) -> np.ndarray:
    """번호판을 차량 뒷모습 위에 붙여 인수·반납 사진 한 장을 만든다."""
    scene = np.zeros((SCENE_H, SCENE_W, 3), dtype=np.uint8)
    if condition.scene == "INDOOR":
        draw_indoor(scene)
    else:
        draw_outdoor(scene)

    # 차체: 뒷유리, 범퍼, 후미등을 단순한 도형으로 표현한다.
    cv2.rectangle(scene, (150, 150), (570, 430), body_color, -1)
    cv2.rectangle(scene, (190, 175), (530, 265), (175, 188, 198), -1)
    cv2.rectangle(scene, (155, 300), (235, 330), (40, 40, 170), -1)
    cv2.rectangle(scene, (485, 300), (565, 330), (40, 40, 170), -1)
    cv2.rectangle(scene, (150, 395), (570, 430), (46, 46, 48), -1)
    cv2.circle(scene, (215, 432), 30, (26, 26, 26), -1)
    cv2.circle(scene, (505, 432), 30, (26, 26, 26), -1)

    top, left = 330, (SCENE_W - PLATE_W) // 2
    scene[top:top + PLATE_H, left:left + PLATE_W] = plate
    return scene


def apply_condition(image: np.ndarray, condition: Condition) -> np.ndarray:
    """조명·기울기·흐림을 차례로 적용한다. 순서를 바꾸면 결과가 달라진다."""
    result = image
    if condition.light == "NIGHT":
        result = cv2.convertScaleAbs(result, alpha=0.42, beta=-12)
        # 가로등 한 개가 번호판 쪽만 비추는 상황을 흉내 낸다.
        glow = np.zeros_like(result)
        cv2.circle(glow, (SCENE_W // 2, 360), 190, (70, 70, 62), -1)
        result = cv2.add(result, cv2.GaussianBlur(glow, (99, 99), 0))
    if condition.tilt_deg:
        matrix = cv2.getRotationMatrix2D((SCENE_W / 2, SCENE_H / 2),
                                         condition.tilt_deg, 1.0)
        result = cv2.warpAffine(result, matrix, (SCENE_W, SCENE_H),
                                borderValue=(64, 64, 64))
    if condition.blur:
        kernel = condition.blur if condition.blur % 2 == 1 else condition.blur + 1
        result = cv2.GaussianBlur(result, (kernel, kernel), 0)
    return result


def body_color_of(plate: str) -> tuple[int, int, int]:
    """차량번호에서 차체 색을 정한다. 같은 차는 항상 같은 색으로 나와야 한다."""
    rng = random.Random(plate)
    palette = [(132, 42, 42), (58, 72, 128), (168, 168, 172),
               (42, 42, 46), (210, 212, 214), (64, 96, 72)]
    return palette[rng.randrange(len(palette))]


def render(capture: Capture) -> np.ndarray:
    """촬영 한 건을 이미지로 만든다. 실제로 서 있는 차의 번호를 그린다."""
    condition = condition_of(capture.condition)
    plate = draw_plate(capture.actual_plate)
    scene = compose_vehicle(plate, condition, body_color_of(capture.actual_plate))
    return apply_condition(scene, condition)


def main() -> None:
    parser = argparse.ArgumentParser(description="렌터카 인수·반납 합성 이미지 생성기")
    parser.add_argument("--out", default="data/samples", help="저장 디렉터리")
    parser.add_argument("--only", default="", help="특정 case_id 만 생성")
    parser.add_argument("--quality", type=int, default=92, help="JPEG 품질")
    args = parser.parse_args()

    out_dir = Path(args.out)
    out_dir.mkdir(parents=True, exist_ok=True)
    plan = [c for c in build_plan() if not args.only or c.case_id == args.only]

    rows = []
    for capture in plan:
        image = render(capture)
        path = out_dir / capture.file_name()
        cv2.imwrite(str(path), image, [cv2.IMWRITE_JPEG_QUALITY, args.quality])
        vehicle = by_plate(capture.actual_plate)
        rows.append({**asdict(capture), "file": capture.file_name(),
                     "model": vehicle.model if vehicle else "미등록"})

    truth_path = out_dir / "ground_truth.csv"
    with truth_path.open("w", encoding="utf-8", newline="") as handle:
        writer = csv.DictWriter(handle, fieldnames=list(rows[0].keys()))
        writer.writeheader()
        writer.writerows(rows)

    same = sum(1 for row in rows if row["truth"] == "SAME")
    print(f"이미지 {len(rows)}장을 {out_dir} 에 저장했다.")
    print(f"  같은 차 {same}건 / 다른 차 {len(rows) - same}건")
    print(f"  정답표: {truth_path}")


if __name__ == "__main__":
    main()
