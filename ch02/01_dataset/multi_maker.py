"""차량이 여러 대 들어간 장면을 만드는 생성기.

출차 램프의 광각 카메라를 흉내 낸다. 한 장에 차량 두세 대를 크기를 달리해
배치하므로, 카메라에 가까운 차량일수록 번호판이 크게 찍힌다. 2.3 절 (8) 의
'가까운 순서로 세우기'가 제대로 동작하는지 확인하는 데 쓴다.

sample_maker 의 함수를 그대로 가져다 쓴다. 번호판을 만드는 방법이 두 벌이
되면, 한쪽만 고쳤을 때 평가 결과가 설명되지 않는다.

사용 예:
    python 01_dataset/multi_maker.py --count 8 --out data/multi
"""

from __future__ import annotations

import argparse
import json
import random
import sys
from pathlib import Path

import cv2
import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parent))

from sample_maker import (SCENE_H, SCENE_W, draw_plate, draw_scene,  # noqa: E402
                          paste_plate, quad_to_box, random_plate_number)


def compose_multi(rng: random.Random, vehicles: int) -> tuple[np.ndarray, list]:
    """차량 여러 대를 한 장면에 배치한다.

    번호판 폭을 뒤에서 앞으로 갈수록 크게 준다. 멀리 있는 차량의 번호판은
    120px 보다 작아지는데, 이 크기부터는 글자 획이 뭉개져 사람도 읽기 어렵다.
    인식 대상에서 제외되는 경계를 눈으로 확인할 수 있도록 일부러 섞어 둔다.
    """
    scene, _ = draw_scene(rng)
    truths: list[dict] = []

    # 뒤쪽 차량부터 그려야 앞 차량이 위에 겹친다.
    widths = sorted(rng.sample([78, 96, 118, 140, 166], vehicles))
    for order, width in enumerate(widths):
        number = random_plate_number(rng)
        plate = draw_plate(number)
        # 가까운 차량일수록 화면 아래쪽에 놓는다.
        center_y = 210 + int(order * (150 / max(1, vehicles - 1))) \
            if vehicles > 1 else 300
        center_x = rng.randint(120, SCENE_W - 120)
        scene, quad = paste_plate(scene, plate, (center_x, center_y), width,
                                  rng.uniform(-6.0, 6.0), rng.uniform(-3.0, 3.0))
        truths.append({"plate_number": number, "box": list(quad_to_box(quad)),
                       "plate_width": width})

    # 가까운(큰) 번호판이 앞에 오도록 정답도 같은 기준으로 정렬해 둔다.
    truths.sort(key=lambda item: item["plate_width"], reverse=True)
    return scene, truths


def main() -> int:
    parser = argparse.ArgumentParser(description="다중 차량 장면 생성기")
    parser.add_argument("--count", type=int, default=8)
    parser.add_argument("--out", default="data/multi")
    parser.add_argument("--seed", type=int, default=20260207)
    args = parser.parse_args()

    rng = random.Random(args.seed)
    out_dir = Path(args.out)
    (out_dir / "images").mkdir(parents=True, exist_ok=True)

    records = []
    for index in range(1, args.count + 1):
        vehicles = 2 + (index % 2)       # 2대와 3대를 번갈아 만든다
        scene, truths = compose_multi(rng, vehicles)
        name = f"multi_{index:02d}_{vehicles}cars.jpg"
        cv2.imwrite(str(out_dir / "images" / name), scene,
                    [cv2.IMWRITE_JPEG_QUALITY, 92])
        records.append({"file_name": name, "vehicles": vehicles,
                        "plates": truths})
        print(f"{name}  차량 {vehicles}대  "
              f"번호판 폭 {[t['plate_width'] for t in truths]}")

    (out_dir / "ground_truth.json").write_text(
        json.dumps({"image_size": [SCENE_W, SCENE_H], "records": records},
                   ensure_ascii=False, indent=1), encoding="utf-8")
    print(f"\n총 {len(records)}장을 {out_dir} 에 저장했다.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
