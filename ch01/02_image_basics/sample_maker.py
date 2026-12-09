"""실습용 차량·번호판 샘플 이미지를 직접 만들어 주는 도구.

공개 데이터셋을 내려받기 전에도 전처리, 탐지, OCR 실습을 할 수 있도록
합성 이미지를 생성한다. 실제 촬영 이미지는 아니지만 밝기, 기울기, 흐림
같은 조건을 의도적으로 넣을 수 있어 전처리 효과를 비교하기에 좋다.

사용 예:
    python 02_image_basics/sample_maker.py --count 6 --out data/samples
"""

from __future__ import annotations

import argparse
import random
from pathlib import Path

import cv2
import numpy as np
from PIL import Image, ImageDraw, ImageFont

# 운영체제별 한글 글꼴 후보. 앞에서부터 찾아 처음 존재하는 것을 사용한다.
FONT_CANDIDATES = [
    "C:/Windows/Fonts/malgun.ttf",                         # 윈도우 맑은 고딕
    "C:/Windows/Fonts/NanumGothic.ttf",                    # 윈도우 나눔고딕
    "/System/Library/Fonts/AppleSDGothicNeo.ttc",          # macOS
    "/usr/share/fonts/truetype/nanum/NanumGothicBold.ttf",  # 리눅스 나눔고딕
    "/usr/share/fonts/opentype/noto/NotoSansCJK-Bold.ttc",  # 리눅스 Noto
]

# 한국 번호판에 사용되는 한글 문자(일부)
HANGUL = ["가", "나", "다", "라", "마", "거", "너", "더", "러", "머",
          "보", "소", "오", "조", "바", "사", "아", "자", "허", "호"]


def find_font(size: int) -> ImageFont.FreeTypeFont:
    """사용 가능한 한글 글꼴을 찾아 PIL 글꼴 객체로 돌려준다."""
    for path in FONT_CANDIDATES:
        if Path(path).exists():
            return ImageFont.truetype(path, size)
    raise FileNotFoundError(
        "한글 글꼴을 찾지 못했다. FONT_CANDIDATES 에 글꼴 경로를 추가한다."
    )


def random_plate_number() -> str:
    """12가3456 형식의 차량번호 문자열을 무작위로 만든다."""
    head = random.randint(10, 99)
    tail = random.randint(1000, 9999)
    return f"{head}{random.choice(HANGUL)}{tail}"


def draw_plate(number: str, width: int = 360, height: int = 90) -> np.ndarray:
    """흰 바탕 번호판 이미지를 만들어 BGR 배열로 돌려준다."""
    canvas = Image.new("RGB", (width, height), (245, 245, 240))
    draw = ImageDraw.Draw(canvas)
    draw.rectangle([(3, 3), (width - 4, height - 4)], outline=(25, 25, 25), width=4)

    font = find_font(int(height * 0.58))
    box = draw.textbbox((0, 0), number, font=font)
    text_x = (width - (box[2] - box[0])) // 2
    text_y = (height - (box[3] - box[1])) // 2 - box[1] // 2
    draw.text((text_x, text_y), number, font=font, fill=(20, 20, 20))

    # PIL은 RGB 순서, OpenCV는 BGR 순서를 사용하므로 채널을 뒤집는다.
    return cv2.cvtColor(np.array(canvas), cv2.COLOR_RGB2BGR)


def compose_vehicle(plate: np.ndarray) -> np.ndarray:
    """번호판을 차량 모양 배경 위에 합성하여 한 장의 입차 사진을 만든다."""
    height, width = 480, 640
    scene = np.full((height, width, 3), 60, dtype=np.uint8)

    # 바닥(아스팔트)과 차체를 단순한 도형으로 표현한다.
    cv2.rectangle(scene, (0, 330), (width, height), (70, 70, 72), -1)
    cv2.rectangle(scene, (120, 120), (520, 360), (140, 40, 40), -1)
    cv2.rectangle(scene, (165, 150), (475, 235), (190, 200, 210), -1)  # 유리창
    cv2.circle(scene, (200, 365), 34, (25, 25, 25), -1)                # 바퀴
    cv2.circle(scene, (440, 365), 34, (25, 25, 25), -1)

    # 번호판을 차량 하단 중앙에 붙인다.
    plate_h, plate_w = plate.shape[:2]
    top, left = 285, (width - plate_w) // 2
    scene[top:top + plate_h, left:left + plate_w] = plate
    return scene


def apply_condition(image: np.ndarray, condition: str) -> np.ndarray:
    """촬영 조건을 흉내 내어 이미지를 변형한다."""
    if condition == "dark":
        return cv2.convertScaleAbs(image, alpha=0.45, beta=-10)
    if condition == "blur":
        return cv2.GaussianBlur(image, (9, 9), 0)
    if condition == "tilt":
        height, width = image.shape[:2]
        matrix = cv2.getRotationMatrix2D((width / 2, height / 2), 8.0, 1.0)
        return cv2.warpAffine(image, matrix, (width, height),
                              borderValue=(60, 60, 60))
    return image


def main() -> None:
    parser = argparse.ArgumentParser(description="차량·번호판 샘플 이미지 생성기")
    parser.add_argument("--count", type=int, default=6, help="생성할 이미지 수")
    parser.add_argument("--out", default="data/samples", help="저장 디렉터리")
    parser.add_argument("--seed", type=int, default=20260101, help="난수 시드")
    args = parser.parse_args()

    random.seed(args.seed)
    out_dir = Path(args.out)
    (out_dir / "plates").mkdir(parents=True, exist_ok=True)

    conditions = ["normal", "dark", "blur", "tilt"]
    for index in range(args.count):
        number = random_plate_number()
        plate = draw_plate(number)
        scene = compose_vehicle(plate)
        condition = conditions[index % len(conditions)]
        scene = apply_condition(scene, condition)

        scene_path = out_dir / f"vehicle_{index + 1:02d}_{condition}.jpg"
        plate_path = out_dir / "plates" / f"plate_{index + 1:02d}_{number}.jpg"
        cv2.imwrite(str(scene_path), scene, [cv2.IMWRITE_JPEG_QUALITY, 92])
        cv2.imwrite(str(plate_path), plate)
        print(f"생성 완료: {scene_path.name} (번호={number}, 조건={condition})")

    print(f"총 {args.count}장을 {out_dir} 에 저장했다.")


if __name__ == "__main__":
    main()
