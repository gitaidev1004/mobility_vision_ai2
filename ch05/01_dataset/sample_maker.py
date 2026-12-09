"""충전 구역 합성 이미지 생성기(5장 전용).

2장의 생성기는 차량 한 대와 번호판만 그렸다. 5장은 거기에 두 가지를 더
얹어야 한다. 하나는 충전기 기둥이고, 다른 하나는 기둥과 차량을 잇는
케이블이다. 케이블이 있는 장면과 없는 장면을 섞어 두지 않으면 5.3 (6)
의 "영상으로 케이블 연결을 확신할 수 있는가" 라는 질문을 숫자로 답할
수 없다.

케이블을 그릴 때 일부러 어렵게 만들었다. 굵기를 2~4픽셀로 얇게 두고,
차체와 비슷한 밝기를 섞고, 야간에는 거의 보이지 않게 했다. 실제 CCTV
영상이 그렇기 때문이다. 깔끔한 굵은 선으로 그리면 영상 보조 지표의
정확도가 95% 로 나와, 결론이 거꾸로 뒤집힌다.

또 하나 중요한 결정은 **케이블이 없는데 있는 것처럼 보이는 장면**을
일부러 넣은 것이다. 차체 아래 그림자, 주차선, 기둥 옆 배관이 모두
'기둥과 차 사이의 선형 구조'로 보인다. 이 방해물이 없으면 오탐이
생기지 않아 측정이 쓸모없어진다.

사용 예:
    python 01_dataset/sample_maker.py --count 140 --out data/dataset
    python 01_dataset/sample_maker.py --count 20 --seed 7 --out data/tmp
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
    "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",
]

# 번호판 용도 문자. 1장 plate_rules 의 PRIVATE_HANGUL 과 같은 집합이다.
HANGUL = ["가", "나", "다", "라", "마", "거", "너", "더", "러", "머",
          "보", "소", "오", "조", "구", "누", "두", "루", "무", "부"]

#: 촬영 조건. 야간과 비가 섞여야 케이블 판별이 실제로 어려워진다.
CONDITIONS = ["day", "night", "rain"]

#: 차체 색(BGR). 밝은 차와 어두운 차를 섞어 케이블 대비를 다양하게 만든다.
BODY_COLORS = [
    (196, 198, 200), (52, 54, 58), (138, 42, 40), (40, 72, 134),
    (96, 104, 110), (168, 172, 176), (34, 86, 62), (210, 212, 214),
]

#: 구역 코드. 급속 A, 완속 B.
BAYS = ["A-01", "A-02", "A-03", "B-01", "B-02", "B-03"]

SCENE_W, SCENE_H = 640, 440


def find_font(size: int) -> ImageFont.FreeTypeFont:
    """사용 가능한 한글 글꼴을 찾아 PIL 글꼴 객체로 돌려준다."""
    for path in FONT_CANDIDATES:
        if Path(path).exists():
            return ImageFont.truetype(path, size)
    raise FileNotFoundError(
        "한글 글꼴을 찾지 못했다. FONT_CANDIDATES 에 글꼴 경로를 추가한다.")


def random_plate(rng: random.Random) -> str:
    """2019년 이후 3자리 신형 번호판 문자열을 만든다."""
    head = rng.randint(100, 999)
    tail = rng.randint(1000, 9999)
    return f"{head}{rng.choice(HANGUL)}{tail}"


# ---------------------------------------------------------------- 배경
def draw_ground(scene: np.ndarray, rng: random.Random, condition: str) -> None:
    """바닥, 주차선, 충전 구역 표시를 그린다."""
    base = {"day": 128, "night": 46, "rain": 92}[condition]
    scene[:, :] = (base, base + 2, base + 4)

    # 뒤쪽 벽
    wall = base + 24
    cv2.rectangle(scene, (0, 0), (SCENE_W, 150), (wall, wall, wall + 3), -1)
    cv2.line(scene, (0, 150), (SCENE_W, 150), (wall - 18, wall - 18, wall - 16), 2)

    # 주차 구획선. 이 선들이 케이블 오탐의 주요 원인이 된다.
    line = 210 if condition != "night" else 120
    for x in (70, 560):
        cv2.line(scene, (x, 160), (x - 20, SCENE_H), (line, line, line), 3)
    cv2.line(scene, (60, SCENE_H - 24), (580, SCENE_H - 24), (line, line, line), 2)

    # 충전 구역 바닥 표시(초록 사각)
    overlay = scene.copy()
    cv2.rectangle(overlay, (96, 250), (540, SCENE_H - 30), (70, 140, 70), -1)
    cv2.addWeighted(overlay, 0.18, scene, 0.82, 0, scene)


def draw_pillar(scene: np.ndarray, rng: random.Random, condition: str,
                side: str) -> tuple[int, int]:
    """충전기 기둥을 그리고 케이블이 나오는 지점을 돌려준다."""
    x = 48 if side == "left" else SCENE_W - 92
    top, bottom = 150, SCENE_H - 40
    shade = {"day": 196, "night": 78, "rain": 150}[condition]
    cv2.rectangle(scene, (x, top), (x + 44, bottom), (shade, shade, shade), -1)
    cv2.rectangle(scene, (x, top), (x + 44, bottom),
                  (shade - 50, shade - 50, shade - 48), 2)

    # 표시창. 야간에는 스스로 빛나므로 밝게 둔다.
    panel = (40, 190, 90) if condition != "night" else (70, 235, 130)
    cv2.rectangle(scene, (x + 7, top + 18), (x + 37, top + 60), panel, -1)
    cv2.rectangle(scene, (x + 7, top + 18), (x + 37, top + 60), (30, 30, 30), 1)

    # 케이블 거치대
    hook_y = top + 96
    cv2.rectangle(scene, (x + 10, hook_y), (x + 34, hook_y + 12),
                  (shade - 70, shade - 70, shade - 66), -1)

    # 기둥 옆 배관. 케이블과 혼동되는 수직 선형 구조다.
    pipe_x = x - 8 if side == "left" else x + 52
    cv2.line(scene, (pipe_x, top + 10), (pipe_x, bottom - 20),
             (shade - 30, shade - 28, shade - 26), 3)

    return (x + 22 if side == "left" else x + 22, hook_y + 6)


# ---------------------------------------------------------------- 차량
def draw_vehicle(scene: np.ndarray, rng: random.Random, condition: str,
                 color: tuple[int, int, int]) -> dict:
    """차량 한 대를 그리고 차체·번호판·충전구 좌표를 돌려준다."""
    width = rng.randint(300, 360)
    height = rng.randint(118, 142)
    x1 = rng.randint(140, 200)
    y1 = rng.randint(238, 262)
    x2, y2 = x1 + width, y1 + height

    tone = 1.0 if condition == "day" else (0.42 if condition == "night" else 0.78)
    body = tuple(int(c * tone) for c in color)
    cv2.rectangle(scene, (x1, y1), (x2, y2), body, -1)

    # 지붕
    roof = tuple(max(0, c - 18) for c in body)
    cv2.rectangle(scene, (x1 + 56, y1 - 46), (x2 - 64, y1 + 4), roof, -1)
    # 유리창
    glass = tuple(int(c * 0.46) for c in body)
    cv2.rectangle(scene, (x1 + 66, y1 - 38), (x2 - 74, y1 - 2), glass, -1)

    # 바퀴
    for cx in (x1 + 62, x2 - 62):
        cv2.circle(scene, (cx, y2), 24, (22, 22, 24), -1)
        cv2.circle(scene, (cx, y2), 11, (74, 76, 80), -1)

    # 차체 아래 그림자. 수평 선형 구조라 케이블 오탐을 만든다.
    cv2.rectangle(scene, (x1 + 8, y2 - 6), (x2 - 8, y2 + 8), (26, 26, 28), -1)

    # 충전구(차량 측면 앞쪽). 케이블이 꽂히는 자리다.
    port = (x1 + 26, y1 + height // 2)
    cv2.circle(scene, port, 7, (tone and 40, 40, 40), -1)
    cv2.circle(scene, port, 7, (150, 150, 155), 1)

    return {"body": (x1, y1 - 46, x2, y2 + 8), "port": port,
            "plate_anchor": (x1 + width // 2, y2 - 34), "tone": tone}


def draw_plate(scene: np.ndarray, rng: random.Random, condition: str,
               anchor: tuple[int, int], text: str,
               font: ImageFont.FreeTypeFont) -> tuple[int, int, int, int]:
    """번호판을 따로 만들어 원근 변환으로 차체에 붙인다.

    2장과 같은 방식이다. 장면 위에 글자만 얹으면 탐지기가 번호판이라는
    '덩어리'를 배우지 못하고 글자 뭉치만 잡는다.
    """
    pw, ph = 168, 44
    plate = Image.new("RGB", (pw, ph), (242, 244, 246))
    draw = ImageDraw.Draw(plate)
    draw.rectangle([(0, 0), (pw - 1, ph - 1)], outline=(28, 30, 34), width=3)
    box = draw.textbbox((0, 0), text, font=font)
    draw.text(((pw - (box[2] - box[0])) // 2 - box[0],
               (ph - (box[3] - box[1])) // 2 - box[1]),
              text, font=font, fill=(24, 26, 30))
    patch = cv2.cvtColor(np.array(plate), cv2.COLOR_RGB2BGR)

    # 측면에서 본 번호판이므로 약간의 기울기를 준다.
    skew = rng.randint(4, 14)
    src = np.float32([[0, 0], [pw, 0], [pw, ph], [0, ph]])
    dst = np.float32([[0, skew], [pw, 0], [pw, ph], [0, ph + skew]])
    matrix = cv2.getPerspectiveTransform(src, dst)
    warped = cv2.warpPerspective(patch, matrix, (pw, ph + skew),
                                 borderValue=(0, 0, 0))

    scale = rng.uniform(0.52, 0.66)
    tw, th = int(pw * scale), int((ph + skew) * scale)
    warped = cv2.resize(warped, (tw, th), interpolation=cv2.INTER_AREA)

    gain = {"day": 1.0, "night": 0.52, "rain": 0.80}[condition]
    warped = np.clip(warped.astype(np.float32) * gain, 0, 255).astype(np.uint8)

    px = max(0, min(SCENE_W - tw, anchor[0] - tw // 2))
    py = max(0, min(SCENE_H - th, anchor[1] - th // 2))
    region = scene[py:py + th, px:px + tw]
    mask = (warped.sum(axis=2) > 24)
    region[mask] = warped[mask]
    return (px, py, px + tw, py + th)


def draw_cable(scene: np.ndarray, rng: random.Random, condition: str,
               start: tuple[int, int], end: tuple[int, int]) -> None:
    """기둥에서 차량 충전구로 늘어진 케이블을 그린다.

    굵기를 2~4픽셀로 두고 밝기를 배경에 가깝게 섞는다. 깔끔하게 그리면
    영상만으로 연결을 판별할 수 있게 되어, 측정 결과가 현실과 달라진다.
    """
    sag = rng.randint(28, 58)
    mid = ((start[0] + end[0]) // 2, max(start[1], end[1]) + sag)
    points = []
    for step in range(0, 41):
        t = step / 40.0
        x = (1 - t) ** 2 * start[0] + 2 * (1 - t) * t * mid[0] + t ** 2 * end[0]
        y = (1 - t) ** 2 * start[1] + 2 * (1 - t) * t * mid[1] + t ** 2 * end[1]
        points.append((int(x), int(y)))
    shade = {"day": 46, "night": 30, "rain": 40}[condition]
    thickness = rng.randint(2, 4)
    for index in range(len(points) - 1):
        cv2.line(scene, points[index], points[index + 1],
                 (shade, shade, shade + 4), thickness)


def add_noise(scene: np.ndarray, sigma: float) -> np.ndarray:
    """가우시안 노이즈를 얹는다.

    `cv2.add(scene, noise.astype(np.uint8))` 로 쓰면 안 된다. 노이즈의
    음수값이 uint8 로 바뀌며 250 근처로 감싸 올라가, 화면 전체가 소금
    뿌린 것처럼 된다. 처음 이 함수를 그렇게 썼다가 주간 영상의 평균
    밝기가 185 까지 치솟는 것을 보고 찾아냈다. 반드시 부호 있는 자료형
    으로 더한 뒤 잘라야 한다.
    """
    noise = np.random.normal(0.0, sigma, scene.shape)
    return np.clip(scene.astype(np.float32) + noise, 0, 255).astype(np.uint8)


def apply_condition(scene: np.ndarray, rng: random.Random,
                    condition: str) -> np.ndarray:
    """조건별 후처리. 노이즈와 빗줄기를 얹는다."""
    if condition == "night":
        # 기둥 조명 하나만 켜진 상황을 흉내 낸다.
        glow = np.zeros_like(scene, dtype=np.float32)
        cv2.circle(glow, (rng.randint(120, 520), 180), 190,
                   (34, 34, 30), -1)
        glow = cv2.GaussianBlur(glow, (0, 0), 80)
        scene = np.clip(scene.astype(np.float32) + glow, 0, 255).astype(np.uint8)
        scene = add_noise(scene, 6.0)
    elif condition == "rain":
        overlay = scene.copy()
        for _ in range(rng.randint(70, 130)):
            x, y = rng.randint(0, SCENE_W), rng.randint(0, SCENE_H)
            cv2.line(overlay, (x, y), (x - 3, y + rng.randint(10, 22)),
                     (190, 192, 196), 1)
        cv2.addWeighted(overlay, 0.35, scene, 0.65, 0, scene)
        scene = cv2.GaussianBlur(scene, (3, 3), 0)
        # 젖은 바닥의 청색 기운
        scene[:, :, 0] = np.clip(scene[:, :, 0].astype(np.int16) + 14,
                                 0, 255).astype(np.uint8)
    else:
        scene = add_noise(scene, 3.0)
    return scene


# ---------------------------------------------------------------- 한 장
def make_one(index: int, rng: random.Random,
             font: ImageFont.FreeTypeFont) -> tuple[np.ndarray, dict]:
    """이미지 한 장과 그 정답을 만든다."""
    condition = CONDITIONS[index % len(CONDITIONS)]
    bay = BAYS[index % len(BAYS)]
    side = "left" if index % 2 == 0 else "right"
    # 전체의 60% 는 케이블이 꽂혀 있다. 실제 충전소의 주간 이용률에 맞췄다.
    linked = rng.random() < 0.60

    scene = np.zeros((SCENE_H, SCENE_W, 3), dtype=np.uint8)
    draw_ground(scene, rng, condition)
    hook = draw_pillar(scene, rng, condition, side)
    car = draw_vehicle(scene, rng, condition, rng.choice(BODY_COLORS))
    plate_text = random_plate(rng)
    plate_box = draw_plate(scene, rng, condition, car["plate_anchor"],
                           plate_text, font)
    if linked:
        draw_cable(scene, rng, condition, hook, car["port"])
    scene = apply_condition(scene, rng, condition)

    truth = {
        "file": f"bay_{index:03d}_{condition}.jpg",
        "bay": bay,
        "charger_id": "CHG-" + bay,
        "condition": condition,
        "pillar_side": side,
        "cable_linked": linked,
        "plate_text": plate_text,
        "vehicle_box": [int(v) for v in car["body"]],
        "plate_box": [int(v) for v in plate_box],
        "port": [int(v) for v in car["port"]],
        "hook": [int(v) for v in hook],
    }
    return scene, truth


def write_label(path: Path, truth: dict) -> None:
    """YOLO 형식 라벨. 0=vehicle, 1=plate."""
    lines = []
    for cls, key in ((0, "vehicle_box"), (1, "plate_box")):
        x1, y1, x2, y2 = truth[key]
        cx = (x1 + x2) / 2 / SCENE_W
        cy = (y1 + y2) / 2 / SCENE_H
        bw = (x2 - x1) / SCENE_W
        bh = (y2 - y1) / SCENE_H
        lines.append(f"{cls} {cx:.6f} {cy:.6f} {bw:.6f} {bh:.6f}")
    path.write_text("\n".join(lines) + "\n", encoding="utf-8")


def main() -> int:
    parser = argparse.ArgumentParser(description="충전 구역 합성 이미지 생성기")
    parser.add_argument("--count", type=int, default=140)
    parser.add_argument("--out", default="data/dataset")
    parser.add_argument("--seed", type=int, default=20260514)
    args = parser.parse_args()

    rng = random.Random(args.seed)
    np.random.seed(args.seed % (2 ** 32))
    font = find_font(24)

    out = Path(args.out)
    (out / "images").mkdir(parents=True, exist_ok=True)
    (out / "labels").mkdir(parents=True, exist_ok=True)

    truths = []
    for index in range(1, args.count + 1):
        scene, truth = make_one(index, rng, font)
        cv2.imwrite(str(out / "images" / truth["file"]), scene,
                    [int(cv2.IMWRITE_JPEG_QUALITY), 92])
        write_label((out / "labels" / truth["file"]).with_suffix(".txt"), truth)
        truths.append(truth)

    (out / "ground_truth.json").write_text(
        json.dumps(truths, ensure_ascii=False, indent=2), encoding="utf-8")

    linked = sum(1 for t in truths if t["cable_linked"])
    print(f"이미지 {len(truths)}장 생성 → {out}")
    for condition in CONDITIONS:
        subset = [t for t in truths if t["condition"] == condition]
        sub_linked = sum(1 for t in subset if t["cable_linked"])
        print(f"  {condition:<6} {len(subset):>3}장  케이블 연결 {sub_linked:>3}장 "
              f"({sub_linked / max(1, len(subset)):.0%})")
    print(f"  전체 케이블 연결 {linked}장 / 미연결 {len(truths) - linked}장")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
