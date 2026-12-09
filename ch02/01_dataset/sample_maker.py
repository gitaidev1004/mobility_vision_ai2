"""번호판 탐지·인식 실습용 합성 차량 이미지 생성기(2장 전용).

1장의 sample_maker 는 전처리 효과를 눈으로 비교하기 위한 6장짜리 도구였다.
2장은 탐지 모델을 학습하고 조건별 성능을 숫자로 비교해야 하므로, 정답 좌표가
붙은 120장 규모의 데이터셋이 필요하다. 이 스크립트는 그 데이터셋을 만든다.

설계에서 가장 중요한 결정은 **번호판 글자를 장면 위에 직접 그리지 않는다**는
점이다. 번호판 이미지를 따로 만들어 원근 변환으로 차체에 붙이면, 번호판은
'테두리를 가진 한 덩어리의 사각형'이 된다. 반대로 장면 위에 글자만 얹으면
글자 획이 장면의 다른 밝기 변화와 섞여, 탐지기가 번호판 영역이 아니라 글자
뭉치만 잡아 버린다. 이 차이는 2.3 절의 평가 수치에서 그대로 드러난다.

사용 예:
    python 01_dataset/sample_maker.py --count 120 --out data/dataset
"""

from __future__ import annotations

import argparse
import json
import random
from pathlib import Path

import cv2
import numpy as np
from PIL import Image, ImageDraw, ImageFont

# 운영체제별 한글 글꼴 후보. 앞에서부터 찾아 처음 존재하는 것을 사용한다.
FONT_CANDIDATES = [
    "C:/Windows/Fonts/malgun.ttf",
    "C:/Windows/Fonts/NanumGothic.ttf",
    "/System/Library/Fonts/AppleSDGothicNeo.ttc",
    "/usr/share/fonts/truetype/nanum/NanumGothicBold.ttf",
    "/usr/share/fonts/opentype/noto/NotoSansCJK-Bold.ttc",
    "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",
]

# 번호판 용도 문자. 1장 plate_rules 의 PRIVATE_HANGUL 과 같은 집합을 쓴다.
HANGUL = ["가", "나", "다", "라", "마", "거", "너", "더", "러", "머",
          "보", "소", "오", "조", "구", "누", "두", "루", "무", "부"]

# 촬영 조건. 네 가지를 같은 비율로 섞어 조건별 성능을 비교할 수 있게 한다.
CONDITIONS = ["day", "night", "backlight", "tilt"]

# 차체 색(BGR). 밝은 차와 어두운 차를 섞어 번호판 대비를 다양하게 만든다.
BODY_COLORS = [
    (196, 198, 200), (52, 54, 58), (138, 42, 40), (40, 72, 134),
    (96, 104, 110), (168, 172, 176), (34, 86, 62), (210, 212, 214),
]

SCENE_W, SCENE_H = 640, 480


def find_font(size: int) -> ImageFont.FreeTypeFont:
    """사용 가능한 한글 글꼴을 찾아 PIL 글꼴 객체로 돌려준다."""
    for path in FONT_CANDIDATES:
        if Path(path).exists():
            return ImageFont.truetype(path, size)
    raise FileNotFoundError(
        "한글 글꼴을 찾지 못했다. FONT_CANDIDATES 에 글꼴 경로를 추가한다."
    )


def random_plate_number(rng: random.Random) -> str:
    """12가3456 형식의 차량번호를 무작위로 만든다."""
    return (f"{rng.randint(10, 99)}"
            f"{rng.choice(HANGUL)}"
            f"{rng.randint(1000, 9999)}")


def draw_plate(number: str, width: int = 400, height: int = 100) -> np.ndarray:
    """흰 바탕 번호판을 BGR 배열로 만든다.

    글자가 번호판 면적의 대부분을 차지하도록 좌우 여백을 줄였다. 글자 블록이
    번호판 안에서 너무 작으면, 윤곽선 기반 탐지기가 글자 블록만 잡아 정답
    사각형과의 IoU 가 0.5 를 넘지 못한다.
    """
    canvas = Image.new("RGB", (width, height), (242, 243, 238))
    draw = ImageDraw.Draw(canvas)
    draw.rectangle([(4, 4), (width - 5, height - 5)],
                   outline=(26, 26, 28), width=5)

    font = find_font(int(height * 0.62))
    box = draw.textbbox((0, 0), number, font=font)
    text_x = (width - (box[2] - box[0])) // 2 - box[0]
    text_y = (height - (box[3] - box[1])) // 2 - box[1]
    draw.text((text_x, text_y), number, font=font, fill=(18, 18, 20))

    return cv2.cvtColor(np.array(canvas), cv2.COLOR_RGB2BGR)


def draw_scene(rng: random.Random) -> np.ndarray:
    """번호판이 없는 주차장 장면과 차체를 그린다.

    여기에는 어떤 글자도 넣지 않는다. 시각 표시나 카메라 이름 같은 자막을
    장면에 얹으면 탐지기가 그 글자 뭉치를 번호판 후보로 잡는다.
    """
    scene = np.full((SCENE_H, SCENE_W, 3), 78, dtype=np.uint8)

    # 뒤쪽 벽과 바닥. 밝기를 살짝 흐트려 단조로운 평면을 피한다.
    cv2.rectangle(scene, (0, 0), (SCENE_W, 300), (92, 94, 98), -1)
    cv2.rectangle(scene, (0, 300), (SCENE_W, SCENE_H), (66, 67, 70), -1)
    for x in range(-60, SCENE_W + 60, 150):
        cv2.line(scene, (x, SCENE_H), (x + 70, 302), (104, 106, 110), 3)

    # 차체. 위치와 크기를 무작위로 흔들어 번호판 좌표가 매번 달라지게 한다.
    body_w = rng.randint(330, 420)
    body_h = rng.randint(210, 250)
    left = rng.randint(70, SCENE_W - body_w - 70)
    top = rng.randint(95, 150)
    color = BODY_COLORS[rng.randrange(len(BODY_COLORS))]

    cv2.rectangle(scene, (left, top), (left + body_w, top + body_h), color, -1)
    glass = (int(color[0] * 0.5 + 110), int(color[1] * 0.5 + 115),
             int(color[2] * 0.5 + 118))
    cv2.rectangle(scene, (left + 38, top + 24),
                  (left + body_w - 38, top + 96), glass, -1)
    cv2.circle(scene, (left + 62, top + body_h + 8), 32, (24, 24, 26), -1)
    cv2.circle(scene, (left + body_w - 62, top + body_h + 8), 32, (24, 24, 26), -1)

    # 전조등. 야간 조건에서 빛 번짐의 근원이 된다.
    cv2.rectangle(scene, (left + 16, top + 118), (left + 70, top + 146),
                  (214, 220, 226), -1)
    cv2.rectangle(scene, (left + body_w - 70, top + 118),
                  (left + body_w - 16, top + 146), (214, 220, 226), -1)

    return scene, (left, top, body_w, body_h)


def paste_plate(scene: np.ndarray, plate: np.ndarray,
                center: tuple[int, int], width: int,
                yaw: float, roll: float) -> tuple[np.ndarray, np.ndarray]:
    """원근 변환으로 번호판을 장면에 붙이고 네 꼭짓점을 돌려준다.

    yaw 는 좌우로 비스듬히 본 정도, roll 은 카메라가 기울어진 정도다. 둘을
    따로 두는 이유는, 기울어진 번호판 조건을 만들 때 어떤 종류의 기울기가
    인식을 더 망가뜨리는지 나눠서 볼 수 있어야 하기 때문이다.
    """
    plate_h, plate_w = plate.shape[:2]
    height = int(round(width * plate_h / plate_w))
    cx, cy = center

    half_w, half_h = width / 2.0, height / 2.0
    # yaw 에 따라 한쪽 변을 짧게 만들어 원근을 흉내 낸다.
    shrink = abs(yaw) / 45.0 * 0.32
    left_scale = 1.0 - shrink if yaw > 0 else 1.0
    right_scale = 1.0 - shrink if yaw < 0 else 1.0

    corners = np.float32([
        [-half_w, -half_h * left_scale],
        [half_w, -half_h * right_scale],
        [half_w, half_h * right_scale],
        [-half_w, half_h * left_scale],
    ])
    theta = np.deg2rad(roll)
    rot = np.float32([[np.cos(theta), -np.sin(theta)],
                      [np.sin(theta), np.cos(theta)]])
    quad = corners @ rot.T + np.float32([cx, cy])

    source = np.float32([[0, 0], [plate_w, 0], [plate_w, plate_h], [0, plate_h]])
    matrix = cv2.getPerspectiveTransform(source, quad)
    warped = cv2.warpPerspective(plate, matrix, (SCENE_W, SCENE_H))

    mask = np.zeros((SCENE_H, SCENE_W), dtype=np.uint8)
    cv2.fillConvexPoly(mask, quad.astype(np.int32), 255)
    blended = scene.copy()
    blended[mask > 0] = warped[mask > 0]
    return blended, quad


def apply_condition(image: np.ndarray, condition: str,
                    quad: np.ndarray, rng: random.Random) -> np.ndarray:
    """촬영 조건을 재현한다. 조건마다 번호판이 망가지는 방식이 다르다."""
    if condition == "night":
        # 전체 밝기를 떨어뜨리고 센서 잡음을 더한다. 번호판은 반사광으로
        # 주변보다 조금 밝게 남겨, 실제 야간 촬영과 비슷한 대비를 만든다.
        dark = cv2.convertScaleAbs(image, alpha=0.30, beta=-6)
        noise = rng.gauss(0, 1)
        gaussian = np.random.default_rng(int(abs(noise) * 1e6) % 2**31)
        dark = np.clip(dark.astype(np.int16)
                       + gaussian.normal(0, 11, dark.shape).astype(np.int16),
                       0, 255).astype(np.uint8)
        # 번호판은 반사 재질이라 주변보다 조금 더 밝게 남는다. 다만 이 값을
        # 크게 주면 번호판만 또렷하게 떠올라 야간이 주간보다 쉬운, 현실과
        # 반대인 데이터셋이 된다. 처음 46 으로 두었다가 그 현상을 겪고 낮췄다.
        glow = np.zeros_like(dark)
        cv2.fillConvexPoly(glow, quad.astype(np.int32), (22, 22, 21))
        return cv2.add(dark, glow)

    if condition == "backlight":
        # 차 뒤쪽에서 강한 빛이 들어오는 상황. 장면 상단이 날아가고 번호판은
        # 상대적으로 어두워져 대비가 무너진다.
        gradient = np.tile(
            np.linspace(150, 0, SCENE_H, dtype=np.float32).reshape(-1, 1),
            (1, SCENE_W))
        lifted = np.clip(image.astype(np.float32)
                         + gradient[:, :, None] * 0.95, 0, 255)
        shaded = lifted.copy()
        shade = np.zeros((SCENE_H, SCENE_W), dtype=np.uint8)
        cv2.fillConvexPoly(shade, quad.astype(np.int32), 255)
        shaded[shade > 0] = shaded[shade > 0] * 0.55
        return cv2.GaussianBlur(shaded.astype(np.uint8), (3, 3), 0)

    if condition == "tilt":
        # 번호판 자체를 이미 기울여 붙였으므로, 여기서는 가벼운 흐림만 준다.
        return cv2.GaussianBlur(image, (3, 3), 0)

    return image


def quad_to_box(quad: np.ndarray) -> tuple[int, int, int, int]:
    """네 꼭짓점을 감싸는 축 정렬 사각형으로 바꾼다(정답 좌표)."""
    xs, ys = quad[:, 0], quad[:, 1]
    return (int(max(0, round(xs.min()))), int(max(0, round(ys.min()))),
            int(min(SCENE_W, round(xs.max()))), int(min(SCENE_H, round(ys.max()))))


def yolo_label(box: tuple[int, int, int, int]) -> str:
    """YOLO 라벨 한 줄(클래스 중심x 중심y 너비 높이, 모두 0~1 정규화)."""
    x1, y1, x2, y2 = box
    return (f"0 {((x1 + x2) / 2) / SCENE_W:.6f} {((y1 + y2) / 2) / SCENE_H:.6f} "
            f"{(x2 - x1) / SCENE_W:.6f} {(y2 - y1) / SCENE_H:.6f}")


def build_one(index: int, condition: str, rng: random.Random) -> dict:
    """이미지 한 장과 그 정답 정보를 만든다."""
    number = random_plate_number(rng)
    plate = draw_plate(number)
    scene, (left, top, body_w, body_h) = draw_scene(rng)

    plate_width = rng.randint(132, 174)
    center = (left + body_w // 2 + rng.randint(-14, 14),
              top + body_h - rng.randint(28, 46))

    if condition == "tilt":
        yaw = rng.choice([-1, 1]) * rng.uniform(16.0, 30.0)
        roll = rng.choice([-1, 1]) * rng.uniform(7.0, 13.0)
    else:
        yaw = rng.uniform(-7.0, 7.0)
        roll = rng.uniform(-2.5, 2.5)

    composed, quad = paste_plate(scene, plate, center, plate_width, yaw, roll)
    final = apply_condition(composed, condition, quad, rng)
    box = quad_to_box(quad)

    return {
        "index": index,
        "file_name": f"car_{index:03d}_{condition}.jpg",
        "condition": condition,
        "plate_number": number,
        "box": list(box),
        "plate_width": plate_width,
        "yaw": round(yaw, 2),
        "roll": round(roll, 2),
        "image": final,
    }


def main() -> int:
    parser = argparse.ArgumentParser(description="2장 번호판 데이터셋 생성기")
    parser.add_argument("--count", type=int, default=120, help="생성할 이미지 수")
    parser.add_argument("--out", default="data/dataset", help="저장 디렉터리")
    parser.add_argument("--seed", type=int, default=20260201, help="난수 시드")
    args = parser.parse_args()

    rng = random.Random(args.seed)
    out_dir = Path(args.out)
    (out_dir / "images").mkdir(parents=True, exist_ok=True)
    (out_dir / "labels").mkdir(parents=True, exist_ok=True)

    records: list[dict] = []
    counts = {name: 0 for name in CONDITIONS}

    for index in range(1, args.count + 1):
        condition = CONDITIONS[(index - 1) % len(CONDITIONS)]
        record = build_one(index, condition, rng)
        image = record.pop("image")

        cv2.imwrite(str(out_dir / "images" / record["file_name"]), image,
                    [cv2.IMWRITE_JPEG_QUALITY, 92])
        label_path = out_dir / "labels" / (Path(record["file_name"]).stem + ".txt")
        label_path.write_text(yolo_label(tuple(record["box"])) + "\n",
                              encoding="utf-8")

        counts[condition] += 1
        records.append(record)

    truth_path = out_dir / "ground_truth.json"
    truth_path.write_text(
        json.dumps({"image_size": [SCENE_W, SCENE_H], "records": records},
                   ensure_ascii=False, indent=1),
        encoding="utf-8")

    print(f"생성한 이미지 : {len(records)}장")
    for name in CONDITIONS:
        print(f"  {name:<10} {counts[name]:>3}장")
    print(f"정답 파일     : {truth_path}")
    print(f"YOLO 라벨     : {out_dir / 'labels'} ({len(records)}개)")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
