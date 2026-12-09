"""파이썬 판정기와 자바 판정기가 같은 답을 내는지 맞춰 본다.

같은 규칙을 두 언어로 적으면 반드시 어긋난다. 임계값 비교에 `>` 를 쓸지
`>=` 를 쓸지, 반올림을 어디서 할지 같은 사소한 차이가 경계값에서 드러난다.
그 차이는 평소에는 보이지 않다가, 잔여 공간이 한 면씩 어긋나는 민원으로
나타난다.

이 스크립트는 같은 입력을 두 구현에 넣고 IoA 와 상태를 비교한다. 자바 쪽은
JSON 을 받아 결과를 JSON 으로 돌려주는 작은 하네스를 거친다.

    python3 cross_check_policy.py
"""

from __future__ import annotations

import json
import os
import random
import subprocess
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(HERE, "..", "03_occupancy"))

from geometry import ioa, iou                               # noqa: E402
from occupancy import (OccupancyThresholds, SlotShape,      # noqa: E402
                       evaluate_scan)

BACKEND = os.path.join(HERE, "..", "05_backend")
CLASSES = os.path.join(BACKEND, "build", "selfcheck")
CASES = 200


def random_case(rng: random.Random) -> dict[str, object]:
    """사다리꼴 주차면 두 개와 차량 박스 하나를 무작위로 만든다."""
    left = rng.uniform(0, 400)
    top = rng.uniform(0, 300)
    width = rng.uniform(80, 260)
    height = rng.uniform(70, 240)
    skew = rng.uniform(-0.35, 0.35) * width
    first = [(left, top + height), (left + width, top + height),
             (left + width - skew, top), (left - skew, top)]
    second = [(x + width, y) for x, y in first]

    box_left = left + rng.uniform(-width * 0.6, width * 1.4)
    box_top = top + rng.uniform(-height * 0.3, height * 0.9)
    box = (box_left, box_top,
           box_left + width * rng.uniform(0.35, 1.9),
           box_top + height * rng.uniform(0.35, 1.6))
    return {"slots": [first, second], "box": [round(v, 4) for v in box]}


def run_java(cases: list[dict[str, object]]) -> list[dict[str, object]]:
    """자바 하네스를 한 번만 띄워 모든 경우를 돌린다."""
    payload = json.dumps(cases, ensure_ascii=False)
    result = subprocess.run(
        ["java", "-Dstdout.encoding=UTF-8", "-cp", CLASSES, "PolicyBridge"],
        input=payload, capture_output=True, text=True, check=True)
    return json.loads(result.stdout)


def main() -> int:
    rng = random.Random(20260424)
    cases = [random_case(rng) for _ in range(CASES)]
    limits = OccupancyThresholds()

    expected: list[dict[str, object]] = []
    for case in cases:
        shapes = [SlotShape("A-01", [tuple(p) for p in case["slots"][0]]),
                  SlotShape("A-02", [tuple(p) for p in case["slots"][1]])]
        box = tuple(case["box"])
        readings = evaluate_scan(shapes, [box], limits)
        expected.append({
            "ioa": [round(ioa(shape.polygon, box), 9) for shape in shapes],
            "iou": [round(iou(shape.polygon, box), 9) for shape in shapes],
            "state": [reading.state.value for reading in readings],
            "straddling": [reading.straddling for reading in readings],
            "merged": [reading.merged for reading in readings],
        })

    actual = run_java(cases)
    mismatched = 0
    worst = 0.0
    for index, (left, right) in enumerate(zip(expected, actual)):
        for key in ("ioa", "iou"):
            for a, b in zip(left[key], right[key]):
                worst = max(worst, abs(a - b))
        same = (left["state"] == right["state"]
                and left["straddling"] == right["straddling"]
                and left["merged"] == right["merged"])
        if not same or worst > 1e-9:
            if not same:
                mismatched += 1
                if mismatched <= 5:
                    print(f"[{index:3d}] 파이썬 {left['state']} "
                          f"{left['straddling']} / 자바 {right['state']} "
                          f"{right['straddling']}")

    print(f"무작위 경우 {CASES}건 비교")
    print(f"IoA·IoU 최대 차이 : {worst:.3e}")
    print(f"상태 불일치       : {mismatched}건")
    if mismatched == 0 and worst < 1e-9:
        print("두 구현이 같은 판정을 내린다.")
        return 0
    print("두 구현이 어긋난다. 임계값 비교 방향을 확인할 것.")
    return 1


if __name__ == "__main__":
    sys.exit(main())
