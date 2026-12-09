"""주차면 점유 스캔 한 번을 끝까지 돌려 본다.

이 스크립트가 4.3 의 파이프라인 전체를 한 줄로 보여 준다.

    배경 등록 → 차량 탐지 → 면별 IoA → 상태 판정 → 선 침범 조정
              → (별도 경로) 번호판 인식 → 결합 → 집계

마지막의 결합이 **맨 끝에** 있다는 점이 중요하다. 번호판 인식이 통째로
실패해도 그 앞의 잔여 공간 집계는 아무 영향을 받지 않는다.

    python run_scan.py B1_A_DAY_00.png
"""

from __future__ import annotations

import json
import os
import sys

import cv2

import plate_feed
import plate_link
import slot_layout as layout
from detect_vehicle import BlobDetectorConfig, BlobVehicleDetector
from occupancy import (OccupancyThresholds, evaluate_scan, occupancy_rate,
                       summarize)

DATA = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "data")


def load(image_name: str):
    with open(os.path.join(DATA, "truth.json"), encoding="utf-8") as handle:
        truth = json.load(handle)
    record = next(r for r in truth["records"] if r["image"] == image_name)
    zone = next(z for z in layout.all_zones()
                if z.camera_id == record["camera_id"])
    image = cv2.imread(os.path.join(DATA, "samples", "lot", image_name))
    background = cv2.imread(os.path.join(DATA, "samples", "background",
                                         record["background"]))
    return record, zone, image, background


def main(image_name: str) -> None:
    record, zone, image, background = load(image_name)
    shapes = zone.slots()
    limits = OccupancyThresholds()

    detector = BlobVehicleDetector(BlobDetectorConfig(suppress_shadow=True),
                                   background)
    boxes = detector.detect(image)
    readings = evaluate_scan(shapes, [box.rect for box in boxes], limits)
    plates = plate_feed.feed(zone, record)
    occupants = plate_link.link(shapes, readings, plates)

    print(f"이미지   {image_name}  ({record['condition']} 조건)")
    print(f"카메라   {record['camera_id']}  "
          f"{record['floor_label']}층 {record['zone_code']}구역")
    print(f"탐지     차량 {len(boxes)}대 · 번호판 인식 {len(plates)}건")
    print(f"임계값   점유 {limits.occupied_ioa} · 공실 {limits.free_ioa} · "
          f"침범 {limits.straddle_ioa}")
    print()

    truth_set = set(record["occupied_slots"])
    header = (f"{'주차면':<12}{'종류':<10}{'IoA':>7}{'조정':>7}"
              f"{'판정':>11}{'정답':>7}{'번호판':>11}{'처리':>8}")
    print(header)
    print("-" * 76)
    occupant_by_code = {o.slot_code: o for o in occupants}
    for shape, reading in zip(shapes, readings):
        occupant = occupant_by_code[reading.slot_code]
        actual = "점유" if reading.slot_code in truth_set else "공실"
        guessed = reading.label()
        mark = " " if (guessed == "FREE") == (actual == "공실") else "*"
        print(f"{reading.slot_code:<12}{shape.slot_type:<10}"
              f"{reading.raw_ioa:>7.3f}{reading.effective_ioa:>7.3f}"
              f"{guessed:>11}{actual:>7}{occupant.plate_number or '-':>11}"
              f"{occupant.decision or '-':>8}{mark}")

    counts = summarize(readings)
    linked = plate_link.summarize(occupants)
    print("-" * 76)
    print(f"집계     전체 {counts['total']}면 · 점유 {counts['occupied']} · "
          f"공실 {counts['free']} · 보류 {counts['uncertain']} · "
          f"선침범 {counts['straddling']}")
    print(f"점유율   {occupancy_rate(counts) * 100:.1f}%  "
          f"(정답 {len(truth_set)}면, {len(truth_set) / counts['total'] * 100:.1f}%)")
    print(f"번호판   점유 면 {linked['occupied']}개 중 "
          f"{linked['with_plate']}개 확보 "
          f"({plate_link.plate_rate(linked) * 100:.1f}%) · "
          f"미확보 {linked['occupied_without_plate']} · "
          f"형식오류 {linked['invalid_plate']}")


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else "B1_A_DAY_00.png")
