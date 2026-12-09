"""입차·출차와 주차면 상태 변경 시나리오(4.7 (2)).

서버 없이 규칙만으로 돌린다. 시나리오를 표로 적고, 한 줄씩 밀어 넣으며
기대한 상태가 나오는지 본다. 이렇게 해 두면 임계값이나 확정 프레임 수를
바꿨을 때 어느 시나리오가 깨지는지 몇 초 만에 안다.

여섯 가지 상황을 다룬다.

  1. 정상 입차 — 3프레임 뒤 점유 확정
  2. 정상 출차 — 3프레임 뒤 공실 확정
  3. 보행자 통과 — 한 프레임 튀어도 상태가 안 바뀐다
  4. 그림자 통과 — 두 프레임 튀어도 안 바뀐다
  5. 판정 보류 끼어들기 — 연속이 끊겨 확정이 늦춰진다
  6. 선 침범 — 두 면이 표시되고 한 면만 점유

    python3 scenario_entry_exit.py
"""

from __future__ import annotations

import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(HERE, "..", "03_occupancy"))

from occupancy import (HysteresisTracker, OccupancyThresholds,  # noqa: E402
                       SlotShape, SlotState, _SlotTrack, evaluate_scan)

SQUARE = [(0.0, 0.0), (100.0, 0.0), (100.0, 100.0), (0.0, 100.0)]
RIGHT = [(100.0, 0.0), (200.0, 0.0), (200.0, 100.0), (100.0, 100.0)]

# 프레임마다 넣을 차량 박스. None 은 차가 없는 프레임이다.
FULL = (0.0, 0.0, 100.0, 100.0)        # IoA 1.00 → 점유
HALF = (0.0, 0.0, 40.0, 100.0)         # IoA 0.40 → 보류
NONE = None

SCENARIOS: list[tuple[str, SlotState, list, list[SlotState]]] = [
    ("정상 입차", SlotState.FREE,
     [NONE, FULL, FULL, FULL, FULL],
     [SlotState.FREE, SlotState.FREE, SlotState.FREE,
      SlotState.OCCUPIED, SlotState.OCCUPIED]),

    ("정상 출차", SlotState.OCCUPIED,
     [FULL, NONE, NONE, NONE, NONE],
     [SlotState.OCCUPIED, SlotState.OCCUPIED, SlotState.OCCUPIED,
      SlotState.FREE, SlotState.FREE]),

    ("보행자 1프레임 통과", SlotState.FREE,
     [NONE, FULL, NONE, NONE, NONE],
     [SlotState.FREE] * 5),

    ("그림자 2프레임 통과", SlotState.FREE,
     [NONE, FULL, FULL, NONE, NONE],
     [SlotState.FREE] * 5),

    ("보류가 끼어든 입차", SlotState.FREE,
     [FULL, FULL, HALF, FULL, FULL, FULL],
     [SlotState.FREE, SlotState.FREE, SlotState.FREE,
      SlotState.FREE, SlotState.FREE, SlotState.OCCUPIED]),
]


def run_one(name: str, start: SlotState, boxes: list,
            expected: list[SlotState]) -> tuple[int, int]:
    """시나리오 하나를 프레임 단위로 밀어 넣는다."""
    shapes = [SlotShape("A-01", SQUARE)]
    tracker = HysteresisTracker(thresholds=OccupancyThresholds())
    # 시작 상태를 심는다. 서버를 다시 띄운 직후를 흉내 내는 것이다.
    tracker.tracks["A-01"] = _SlotTrack(state=start)

    passed = failed = 0
    print(f"\n[{name}]  시작 상태 {start.value}")
    print(f"  {'프레임':>6}{'IoA':>8}{'한프레임판정':>14}"
          f"{'확정상태':>12}{'기대':>12}  결과")
    for index, box in enumerate(boxes):
        readings = evaluate_scan(shapes, [box] if box else [])
        confirmed = tracker.feed(readings)
        actual = confirmed["A-01"]
        want = expected[index]
        ok = actual is want
        passed += ok
        failed += not ok
        print(f"  {index + 1:>6}{readings[0].effective_ioa:>8.2f}"
              f"{readings[0].state.value:>14}{actual.value:>12}"
              f"{want.value:>12}  {'PASS' if ok else 'FAIL'}")
    return passed, failed


def run_straddle() -> tuple[int, int]:
    """선 침범 시나리오는 면이 둘이라 따로 본다."""
    shapes = [SlotShape("A-01", SQUARE), SlotShape("A-02", RIGHT)]
    readings = evaluate_scan(shapes, [(55.0, 0.0, 155.0, 100.0)])
    checks = [
        ("왼쪽 면 원본 IoA 0.45", round(readings[0].raw_ioa, 2), 0.45),
        ("오른쪽 면 원본 IoA 0.55", round(readings[1].raw_ioa, 2), 0.55),
        ("덜 덮인 면은 조정 후 0", round(readings[0].effective_ioa, 2), 0.0),
        ("왼쪽 면 상태", readings[0].state.value, "FREE"),
        ("오른쪽 면 상태", readings[1].state.value, "OCCUPIED"),
        ("왼쪽 침범 표시", readings[0].straddling, True),
        ("오른쪽 침범 표시", readings[1].straddling, True),
        ("표시 문자열", readings[0].label(), "STRADDLING"),
    ]
    passed = failed = 0
    print("\n[선 침범 — 한 대가 두 면에 걸쳐 섬]")
    for name, actual, want in checks:
        ok = actual == want
        passed += ok
        failed += not ok
        print(f"  {name:<28} 기대 {str(want):<12} 결과 {str(actual):<12}"
              f"  {'PASS' if ok else 'FAIL'}")
    return passed, failed


def main() -> int:
    total_pass = total_fail = 0
    for name, start, boxes, expected in SCENARIOS:
        passed, failed = run_one(name, start, boxes, expected)
        total_pass += passed
        total_fail += failed
    passed, failed = run_straddle()
    total_pass += passed
    total_fail += failed

    print()
    print(f"총 {total_pass + total_fail}건 중 성공 {total_pass}건, "
          f"실패 {total_fail}건")
    return 0 if total_fail == 0 else 1


if __name__ == "__main__":
    sys.exit(main())
