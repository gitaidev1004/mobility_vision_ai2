"""평가용 주차장 이미지 묶음을 만든다.

조건별 성능을 비교하려면 같은 주차면 배치에 조건만 바꾼 이미지가 있어야
한다. 이 스크립트는 구역 8곳 × 조건 3가지 × 반복 4회로 96장을 만들고, 각
이미지의 정답을 한 파일(`truth.json`)에 모은다.

점유율은 층마다 다르게 둔다. 지하 1층은 거의 차고 지하 3층은 비어 있는 것이
실제 주차장의 모습이고, 그래야 층별 혼잡도 안내가 의미를 가진다.
"""

from __future__ import annotations

import json
import os
import random
import sys

import cv2

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)),
                                "..", "03_occupancy"))

import lot_maker                                         # noqa: E402
import slot_layout as layout                             # noqa: E402

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "data")
IMAGE_DIR = os.path.join(ROOT, "samples", "lot")
BACKGROUND_DIR = os.path.join(ROOT, "samples", "background")
LAYOUT_DIR = os.path.join(ROOT, "layout")

CONDITIONS = ["DAY", "NIGHT", "SHADOW"]
REPEATS = 4
# 층별 목표 점유율. 지하로 내려갈수록 비어 있다.
FLOOR_RATE = {1: 0.86, 2: 0.62, 3: 0.28}
# 선 침범을 일부러 넣는 비율(반복 회차 기준)
STRADDLE_ROUND = 3


def background_name(floor_label: str, zone_code: str, condition: str) -> str:
    return f"{floor_label}_{zone_code}_{condition}.png"


def build_backgrounds() -> int:
    """빈 주차장 기준 이미지를 조명 조건마다 한 장씩 만든다.

    현장에서는 영업 종료 뒤 차가 모두 빠진 시간에 카메라마다 한 장씩 찍어
    둔다. 주간용과 야간용을 따로 두는 이유는 조명이 완전히 다른 장면을 전역
    이득 하나로 맞출 수 없기 때문이다.

    그림자 조건의 기준 이미지는 **그림자가 없는 주간 화면**으로 찍는다.
    기준 이미지에 그림자가 들어 있으면 그 그림자가 걷힌 뒤의 프레임이 기준
    보다 밝아져, 빈 바닥이 전경으로 잡히는 반대 방향의 오탐이 생긴다.
    기준은 언제나 '아무것도 없는 상태'여야 한다는 원칙이 여기서 나온다.
    """
    os.makedirs(BACKGROUND_DIR, exist_ok=True)
    count = 0
    for zone in layout.all_zones():
        for condition in CONDITIONS:
            seed = 90000 + zone.floor_no * 100 + ord(zone.zone_code) \
                + CONDITIONS.index(condition)
            base = "DAY" if condition == "SHADOW" else condition
            image, _ = lot_maker.render_zone(zone, [], base, seed)
            cv2.imwrite(os.path.join(BACKGROUND_DIR, background_name(
                zone.floor_label, zone.zone_code, condition)), image)
            count += 1
    return count


def build() -> dict[str, object]:
    os.makedirs(IMAGE_DIR, exist_ok=True)
    os.makedirs(LAYOUT_DIR, exist_ok=True)
    layout.to_json(os.path.join(LAYOUT_DIR, "lot_layout.json"))
    background_count = build_backgrounds()

    records: list[dict[str, object]] = []
    for zone in layout.all_zones():
        rate = FLOOR_RATE[zone.floor_no]
        for condition in CONDITIONS:
            for round_index in range(REPEATS):
                seed = (zone.floor_no * 1000 + ord(zone.zone_code) * 10
                        + CONDITIONS.index(condition) * 100 + round_index)
                rng = random.Random(seed)
                occupied = lot_maker.random_occupancy(rng, rate)
                straddle = None
                if round_index == STRADDLE_ROUND and len(occupied) >= 2:
                    # 침범은 같은 뱅크 안에서만 일어난다. 통로를 건넌 면끼리는
                    # 물리적으로 겹칠 수 없기 때문이다.
                    same_bank = [i for i in occupied
                                 if i < layout.BANK_SLOTS - 1
                                 and (i + 1) not in occupied]
                    if same_bank:
                        straddle = {rng.choice(same_bank): 1.24}
                image, truth = lot_maker.render_zone(
                    zone, occupied, condition, seed, straddle)
                name = (f"{zone.floor_label}_{zone.zone_code}_"
                        f"{condition}_{round_index:02d}.png")
                cv2.imwrite(os.path.join(IMAGE_DIR, name), image)
                truth["image"] = name
                truth["background"] = background_name(
                    zone.floor_label, zone.zone_code, condition)
                records.append(truth)

    summary = {
        "lot_code": "LOT-GANGNAM-01",
        "image_dir": "data/samples/lot",
        "background_dir": "data/samples/background",
        "slot_total": len(layout.all_slots()),
        "image_count": len(records),
        "background_count": background_count,
        "conditions": CONDITIONS,
        "records": records,
    }
    with open(os.path.join(ROOT, "truth.json"), "w", encoding="utf-8") as handle:
        json.dump(summary, handle, ensure_ascii=False, indent=2)
    return summary


def report(summary: dict[str, object]) -> None:
    records = summary["records"]
    print(f"주차장 배치     : 층 {len(layout.FLOORS)}개 · 구역 "
          f"{len(layout.all_zones())}개 · 주차면 {summary['slot_total']}면")
    print(f"주차면 종류     : {layout.type_counts()}")
    print(f"생성 이미지     : {summary['image_count']}장 "
          f"({' / '.join(summary['conditions'])})")
    print(f"배경 기준 이미지: {summary['background_count']}장 "
          f"(구역 × 조명 조건)")
    print()
    print("층  구역  조건      이미지  점유면  침범면")
    print("-" * 52)
    for floor_no, floor_label, zone_codes in layout.FLOORS:
        for zone_code in zone_codes:
            for condition in CONDITIONS:
                picked = [r for r in records
                          if r["floor_label"] == floor_label
                          and r["zone_code"] == zone_code
                          and r["condition"] == condition]
                occupied = sum(len(r["occupied_slots"]) for r in picked)
                straddle = sum(len(r["straddle_slots"]) for r in picked)
                print(f"{floor_label}  {zone_code}    {condition:<8}  "
                      f"{len(picked):>5}  {occupied:>6}  {straddle:>6}")
    total_slots = sum(len(r["occupied_slots"]) for r in records)
    total_cells = len(records) * 10
    print("-" * 52)
    print(f"전체 면 판정 대상 {total_cells}건 중 점유 정답 {total_slots}건 "
          f"(점유율 {total_slots / total_cells * 100:.1f}%)")
    print(f"선 침범 정답 {sum(len(r['straddle_slots']) for r in records)}건")


if __name__ == "__main__":
    report(build())
