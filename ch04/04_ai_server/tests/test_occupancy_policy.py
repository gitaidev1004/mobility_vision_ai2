"""점유 판정 규칙 단위 시험.

FastAPI 도 torch 도 필요 없다. 규칙만 시험하므로 표준 라이브러리로 돌아간다.
임계값을 건드릴 때 가장 먼저 돌려야 하는 시험이다.

`unittest.TestCase` 로 적은 이유는 두 가지다. 표준 라이브러리만으로 돌아
설치가 필요 없고, pytest 도 TestCase 를 그대로 수집하므로 둘 중 아무 쪽으로나
돌릴 수 있다.

    python -m unittest discover -s tests -v
    pytest tests/test_occupancy_policy.py -q
"""
from __future__ import annotations

import os
import sys
import unittest

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)),
                                "..", "..", "03_occupancy"))

from geometry import ioa, iou, polygon_area                # noqa: E402
from occupancy import (HysteresisTracker, OccupancyThresholds,  # noqa: E402
                       SlotShape, SlotState, classify, evaluate_scan,
                       occupancy_rate, summarize)

SQUARE = [(0.0, 0.0), (100.0, 0.0), (100.0, 100.0), (0.0, 100.0)]
RIGHT = [(100.0, 0.0), (200.0, 0.0), (200.0, 100.0), (100.0, 100.0)]
TRAPEZOID = [(0.0, 100.0), (100.0, 100.0), (80.0, 0.0), (20.0, 0.0)]


class GeometryTest(unittest.TestCase):
    """면 넓이와 겹침 계산."""

    def test_polygon_area_handles_trapezoid(self):
        """카메라 시점 때문에 주차면은 사다리꼴이 된다."""
        self.assertAlmostEqual(polygon_area(SQUARE), 10000.0)
        self.assertAlmostEqual(polygon_area(TRAPEZOID), 8000.0)

    def test_ioa_is_exact_at_threshold(self):
        """임계값 정각에서 오차가 생기면 판정이 뒤집힌다.

        절단 교점을 이분법으로 구하던 처음 구현은 0.55 를 0.5499999 로
        돌려줘 점유가 보류로 바뀌었다. 축에 평행한 경계는 정확히 풀어야 한다.
        """
        cases = [((200, 200, 300, 300), 0.00), ((0, 0, 20, 100), 0.20),
                 ((0, 0, 55, 100), 0.55), ((-50, -50, 150, 150), 1.00)]
        for box, expected in cases:
            with self.subTest(box=box):
                self.assertAlmostEqual(ioa(SQUARE, box), expected, places=12)

    def test_ioa_beats_iou_for_large_vehicles(self):
        """큰 차가 작은 면을 덮으면 IoU 가 오히려 떨어진다."""
        big = (-50, -50, 150, 150)
        self.assertAlmostEqual(ioa(SQUARE, big), 1.0)
        self.assertAlmostEqual(iou(SQUARE, big), 0.25)
        # 같은 임계값 0.55 를 쓰면 IoU 는 이 차를 놓친다.
        self.assertLess(iou(SQUARE, big), 0.55)
        self.assertGreaterEqual(ioa(SQUARE, big), 0.55)


class ClassifyTest(unittest.TestCase):
    """임계값 경계."""

    def test_classify_boundaries_are_inclusive(self):
        """두 임계값은 모두 '같을 때 포함'이다."""
        self.assertIs(classify(0.20), SlotState.FREE)
        self.assertIs(classify(0.2001), SlotState.UNCERTAIN)
        self.assertIs(classify(0.5499), SlotState.UNCERTAIN)
        self.assertIs(classify(0.55), SlotState.OCCUPIED)

    def test_invalid_thresholds_are_rejected(self):
        """공실 임계가 점유 임계보다 크면 바로 터져야 한다."""
        with self.assertRaises(ValueError):
            OccupancyThresholds(occupied_ioa=0.30, free_ioa=0.50).validate()
        with self.assertRaises(ValueError):
            OccupancyThresholds(confirm_frames=0).validate()


class StraddleTest(unittest.TestCase):
    """주차선에 걸친 차량과 붙어 선 두 대."""

    def test_straddling_marks_both_but_occupies_one(self):
        """선에 걸친 차는 더 많이 덮은 면만 점유로 잡는다."""
        shapes = [SlotShape("A-01", SQUARE), SlotShape("A-02", RIGHT)]
        readings = evaluate_scan(shapes, [(55, 0, 155, 100)])
        self.assertIs(readings[0].state, SlotState.FREE)
        self.assertIs(readings[1].state, SlotState.OCCUPIED)
        self.assertTrue(readings[0].straddling and readings[1].straddling)
        self.assertEqual(readings[0].label(), "STRADDLING")
        # 잔여 공간은 한 면이다. 양쪽을 점유로 잡으면 한 면을 잃는다.
        self.assertEqual(summarize(readings)["free"], 1)

    def test_merged_detection_keeps_both_slots_occupied(self):
        """붙어 선 두 대가 한 덩어리로 잡히면 두 면 모두 점유다."""
        shapes = [SlotShape("A-01", SQUARE), SlotShape("A-02", RIGHT)]
        readings = evaluate_scan(shapes, [(0, 0, 200, 100)])
        self.assertTrue(all(r.state is SlotState.OCCUPIED for r in readings))
        self.assertTrue(all(r.merged for r in readings))
        self.assertFalse(any(r.straddling for r in readings))


class HysteresisTest(unittest.TestCase):
    """연속 프레임 확정."""

    def test_hysteresis_needs_three_frames(self):
        """연속 3프레임이 같아야 확정 상태가 바뀐다."""
        tracker = HysteresisTracker()
        shapes = [SlotShape("A-01", SQUARE)]
        occupied = (0, 0, 100, 100)
        for _ in range(2):
            confirmed = tracker.feed(evaluate_scan(shapes, [occupied]))
            self.assertIs(confirmed["A-01"], SlotState.FREE)
        confirmed = tracker.feed(evaluate_scan(shapes, [occupied]))
        self.assertIs(confirmed["A-01"], SlotState.OCCUPIED)
        self.assertEqual(tracker.change_count(), 1)

    def test_uncertain_frame_does_not_reset_state(self):
        """보류는 '모른다'일 뿐 직전 상태를 뒤집을 근거가 아니다."""
        tracker = HysteresisTracker()
        shapes = [SlotShape("A-01", SQUARE)]
        for _ in range(3):
            tracker.feed(evaluate_scan(shapes, [(0, 0, 100, 100)]))
        self.assertIs(tracker.state_of("A-01"), SlotState.OCCUPIED)
        confirmed = tracker.feed(evaluate_scan(shapes, [(0, 0, 40, 100)]))
        self.assertIs(confirmed["A-01"], SlotState.OCCUPIED)


class SeparationTest(unittest.TestCase):
    """점유 판정과 번호판 인식의 분리."""

    def test_plate_absence_never_changes_state(self):
        """번호판은 이 함수에 들어오지도 않는다. 분리의 증거다."""
        shapes = [SlotShape("A-01", SQUARE)]
        readings = evaluate_scan(shapes, [(0, 0, 100, 100)])
        self.assertIs(readings[0].state, SlotState.OCCUPIED)

    def test_occupancy_rate_counts_uncertain_in_denominator(self):
        """보류를 분모에서 빼면 흐린 날 점유율이 갑자기 100%에 가까워진다."""
        shapes = [SlotShape(f"A-{i:02d}", SQUARE) for i in range(4)]
        readings = evaluate_scan(shapes, [(0, 0, 100, 100)])
        counts = summarize(readings)
        self.assertEqual(counts["total"], 4)
        self.assertAlmostEqual(occupancy_rate(counts), 0.25)


if __name__ == "__main__":
    unittest.main(verbosity=2)
