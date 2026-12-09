"""아파트 출입구 차량 이미지를 합성해 실습용 데이터셋을 만든다.

2장의 주차장 입구와 달리 공동주택 출입구는 촬영 조건이 훨씬 거칠다.
차단기와 경비실 구조물이 번호판을 가리고, 야간에는 보안등 하나로
버티고, 비가 오면 유막 때문에 글자 테두리가 번진다. 이 스크립트는
그런 조건을 네 가지로 나누어 같은 차량번호를 여러 조건으로 찍은
것처럼 만들어 준다.

정답 번호는 파일 이름이 아니라 manifest.json 에 따로 적는다.
파일 이름에서 정답을 읽는 방식은 평가 스크립트가 자기도 모르게
정답을 베끼게 되므로, 3장에서는 처음부터 분리해 둔다.

사용 예:
    python 01_dataset/sample_maker.py --count 40 --out data/samples
"""

from __future__ import annotations

import argparse
import json
import random
from pathlib import Path

import cv2
import numpy as np
from PIL import Image, ImageDraw, ImageFont

# 운영체제별 한글 글꼴 후보. 앞에서부터 찾아 처음 존재하는 것을 쓴다.
FONT_CANDIDATES = [
    "C:/Windows/Fonts/malgun.ttf",
    "C:/Windows/Fonts/NanumGothic.ttf",
    "/System/Library/Fonts/AppleSDGothicNeo.ttc",
    "/usr/share/fonts/truetype/nanum/NanumGothicBold.ttf",
    "/usr/share/fonts/opentype/noto/NotoSansCJK-Bold.ttc",
    "/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc",
]

# 아파트 출입구에서 실제로 보게 되는 용도 문자만 추린다.
HANGUL = ["가", "나", "다", "라", "마", "거", "너", "더", "러", "머",
          "보", "소", "오", "조", "하", "허", "호"]

CONDITIONS = ["day", "night", "rain", "tilt"]

PLATE_W = 330
PLATE_H = 84
SCENE_W = 640
SCENE_H = 480


def find_font(size: int) -> ImageFont.FreeTypeFont:
    """사용 가능한 한글 글꼴을 찾아 PIL 글꼴 객체로 돌려준다."""
    for path in FONT_CANDIDATES:
        if Path(path).exists():
            return ImageFont.truetype(path, size)
    raise FileNotFoundError(
        "한글 글꼴을 찾지 못했다. FONT_CANDIDATES 에 글꼴 경로를 추가한다.")


def random_plate_number(rng: random.Random) -> str:
    """12가3456 형식의 차량번호를 무작위로 만든다."""
    head = rng.randint(10, 99)
    tail = rng.randint(1000, 9999)
    return f"{head}{rng.choice(HANGUL)}{tail}"


def draw_plate(number: str) -> np.ndarray:
    """흰 바탕 번호판을 그려 BGR 배열로 돌려준다."""
    canvas = Image.new("RGB", (PLATE_W, PLATE_H), (247, 247, 242))
    draw = ImageDraw.Draw(canvas)
    draw.rectangle([(3, 3), (PLATE_W - 4, PLATE_H - 4)],
                   outline=(22, 22, 22), width=4)

    font = find_font(int(PLATE_H * 0.62))
    box = draw.textbbox((0, 0), number, font=font)
    text_x = (PLATE_W - (box[2] - box[0])) // 2 - box[0]
    text_y = (PLATE_H - (box[3] - box[1])) // 2 - box[1]
    draw.text((text_x, text_y), number, font=font, fill=(18, 18, 18))
    return cv2.cvtColor(np.array(canvas), cv2.COLOR_RGB2BGR)


def draw_gate_scene(plate: np.ndarray, rng: random.Random) -> np.ndarray:
    """차단기와 경비실이 있는 출입구 장면 위에 차량과 번호판을 올린다."""
    scene = np.full((SCENE_H, SCENE_W, 3), 96, dtype=np.uint8)

    # 하늘·건물·바닥을 단순한 띠로 나눈다.
    cv2.rectangle(scene, (0, 0), (SCENE_W, 150), (150, 140, 128), -1)
    cv2.rectangle(scene, (0, 150), (SCENE_W, 330), (112, 108, 104), -1)
    cv2.rectangle(scene, (0, 330), (SCENE_W, SCENE_H), (74, 74, 78), -1)

    # 경비실 구조물(왼쪽)과 차단기 기둥(오른쪽)
    cv2.rectangle(scene, (0, 120), (96, 360), (130, 126, 118), -1)
    cv2.rectangle(scene, (14, 160), (82, 250), (170, 185, 195), -1)
    cv2.rectangle(scene, (560, 190), (584, 360), (200, 200, 205), -1)

    # 차량 본체
    body = (rng.randint(60, 180), rng.randint(60, 180), rng.randint(70, 190))
    cv2.rectangle(scene, (138, 140), (520, 362), body, -1)
    cv2.rectangle(scene, (182, 168), (476, 248), (188, 198, 208), -1)
    cv2.circle(scene, (212, 366), 32, (26, 26, 26), -1)
    cv2.circle(scene, (446, 366), 32, (26, 26, 26), -1)

    # 번호판을 차량 하단 중앙에 붙인다.
    top = 272
    left = (SCENE_W - PLATE_W) // 2
    scene[top:top + PLATE_H, left:left + PLATE_W] = plate

    # 차단기 가로봉이 번호판 상단을 살짝 가로지른다. 실제 설치 현장에서
    # 가장 자주 생기는 가림이다.
    cv2.rectangle(scene, (120, 196), (566, 212), (225, 70, 60), -1)
    for x in range(130, 560, 56):
        cv2.rectangle(scene, (x, 196), (x + 26, 212), (242, 242, 242), -1)
    return scene


def apply_condition(image: np.ndarray, condition: str,
                    rng: random.Random) -> np.ndarray:
    """출입구 촬영 조건을 흉내 내어 이미지를 변형한다."""
    if condition == "night":
        dark = cv2.convertScaleAbs(image, alpha=0.42, beta=-8)
        # 보안등 하나가 번호판 쪽만 비추는 상황을 원형 밝기로 표현한다.
        glow = np.zeros_like(dark)
        cv2.circle(glow, (SCENE_W // 2, 300), 170, (70, 68, 60), -1)
        glow = cv2.GaussianBlur(glow, (121, 121), 0)
        lit = cv2.add(dark, glow)
        noise = rng.gauss(0, 1)
        return add_noise(lit, 7.0 + noise)
    if condition == "rain":
        blurred = cv2.GaussianBlur(image, (5, 5), 0)
        streaked = draw_rain(blurred, rng)
        return add_noise(streaked, 5.0)
    if condition == "tilt":
        angle = rng.uniform(5.0, 9.0) * rng.choice([-1, 1])
        matrix = cv2.getRotationMatrix2D((SCENE_W / 2, SCENE_H / 2), angle, 1.0)
        rotated = cv2.warpAffine(image, matrix, (SCENE_W, SCENE_H),
                                 borderValue=(80, 80, 84))
        return add_noise(rotated, 3.0)
    return add_noise(image, 2.0)


def draw_rain(image: np.ndarray, rng: random.Random) -> np.ndarray:
    """빗줄기와 렌즈 물방울을 그려 번호판 글자 테두리를 흐린다."""
    canvas = image.copy()
    for _ in range(220):
        x = rng.randint(0, SCENE_W - 1)
        y = rng.randint(0, SCENE_H - 1)
        length = rng.randint(8, 22)
        cv2.line(canvas, (x, y), (x - 3, y + length), (205, 205, 210), 1)
    for _ in range(14):
        x = rng.randint(180, 470)
        y = rng.randint(260, 350)
        radius = rng.randint(5, 11)
        patch = canvas[max(0, y - radius):y + radius, max(0, x - radius):x + radius]
        if patch.size:
            canvas[max(0, y - radius):y + radius, max(0, x - radius):x + radius] = \
                cv2.GaussianBlur(patch, (9, 9), 0)
    return canvas


def add_noise(image: np.ndarray, sigma: float) -> np.ndarray:
    """카메라 센서 잡음을 더한다. 조건마다 세기를 달리 준다."""
    if sigma <= 0:
        return image
    noise = np.random.normal(0, sigma, image.shape).astype(np.float32)
    return np.clip(image.astype(np.float32) + noise, 0, 255).astype(np.uint8)


def main() -> int:
    parser = argparse.ArgumentParser(description="아파트 출입구 차량 이미지 생성기")
    parser.add_argument("--count", type=int, default=40, help="생성할 이미지 수")
    parser.add_argument("--out", default="data/samples", help="저장 디렉터리")
    parser.add_argument("--seed", type=int, default=20260301, help="난수 시드")
    args = parser.parse_args()

    rng = random.Random(args.seed)
    np.random.seed(args.seed % 2147483647)

    out_dir = Path(args.out)
    out_dir.mkdir(parents=True, exist_ok=True)

    records: list[dict[str, object]] = []
    used: set[str] = set()
    counts = {name: 0 for name in CONDITIONS}

    for index in range(args.count):
        number = random_plate_number(rng)
        while number in used:
            number = random_plate_number(rng)
        used.add(number)

        condition = CONDITIONS[index % len(CONDITIONS)]
        counts[condition] += 1

        plate = draw_plate(number)
        scene = apply_condition(draw_gate_scene(plate, rng), condition, rng)

        name = f"gate_{index + 1:03d}_{condition}.jpg"
        cv2.imwrite(str(out_dir / name), scene, [cv2.IMWRITE_JPEG_QUALITY, 90])
        records.append({"file": name, "plate": number, "condition": condition})

    manifest = out_dir / "manifest.json"
    manifest.write_text(
        json.dumps({"count": len(records), "conditions": counts,
                    "items": records}, ensure_ascii=False, indent=2),
        encoding="utf-8")

    print(f"생성 완료: {len(records)}장 -> {out_dir}")
    for name in CONDITIONS:
        print(f"  {name:<6} {counts[name]:>3}장")
    print(f"정답 목록: {manifest}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
