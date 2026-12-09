"""주차장 조감 합성 이미지 생성기.

주차면 점유 검출을 공부하려면 "주차면이 어디인지"와 "지금 어느 면에 차가
있는지"를 모두 아는 이미지가 필요하다. 실제 주차장 영상은 구하기도 어렵고
정답을 손으로 달아야 하므로, 이 교재는 바닥 평면 치수에서 출발해 이미지를
직접 합성한다. 정답(점유 면 목록, 차량 바닥 좌표, 선 침범 여부)을 생성 쪽에서
알고 있으므로 라벨링 비용이 0 이고, 주간·야간·그림자 조건을 원하는 비율로
섞을 수 있다.

합성 이미지는 실제 CCTV 화면이 아니다. 따라서 여기서 재는 정확도는 "현장에서
이만큼 나온다"는 뜻이 아니라 "판정 규칙과 임계값이 설계대로 동작한다"는 뜻으로
읽어야 한다. 현장 수치는 4.7 (7)에서 따로 다룬다.
"""

from __future__ import annotations

import os
import random
import sys

import cv2
import numpy as np

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)),
                                "..", "03_occupancy"))

import homography                                        # noqa: E402
import slot_layout as layout                             # noqa: E402

# 차종별 치수(폭 m, 길이 m). 주차면은 2.5 m × 5.0 m 이므로 경차는 면의 절반을
# 겨우 채우고 밴은 면 밖으로 삐져나온다. 이 폭의 차이가 4.3 (1)에서 IoU 를
# 버리고 IoA 를 택하는 근거가 된다.
CAR_SIZES: list[tuple[str, float, float, int]] = [
    ("경차", 1.60, 3.62, 2),
    ("승용", 1.82, 4.55, 5),
    ("SUV", 1.96, 4.88, 3),
    ("밴", 2.10, 5.34, 2),
]
CAR_WIDTH_M = 1.82       # 승용차 폭. 주차면 폭 2.5 m 보다 좁다.
CAR_LENGTH_M = 4.55      # 승용차 길이. 주차면 깊이 5.0 m 보다 짧다.

# 차체색 목록. OpenCV 는 BGR 순서로 다루므로 (파랑, 초록, 빨강) 순이다.
# 흰색·은색은 주차선과 밝기가 비슷하고 진회색은 야간에 아스팔트와 거의
# 구분되지 않는다. 쉬운 색만 쓰면 탐지기가 과대평가되므로 일부러 섞어 둔다.
CAR_COLORS: list[tuple[int, int, int]] = [
    (44, 58, 196),     # 빨강
    (196, 74, 52),     # 파랑
    (232, 228, 228),   # 흰색
    (158, 152, 148),   # 은색
    (72, 118, 46),     # 녹색
    (74, 62, 58),      # 진회색 — 야간에 가장 어려운 색
    (42, 146, 190),    # 황토
    (142, 68, 96),     # 보라
    (208, 196, 180),   # 베이지
    (186, 142, 72),    # 하늘
    (96, 54, 110),     # 와인
    (178, 174, 166),   # 밝은 은색
]

ASPHALT = (74, 76, 80)
LINE_COLOR = (226, 228, 232)


def pick_size(rng: random.Random) -> tuple[str, float, float]:
    """차종을 가중 추첨한다. 승용차가 절반, 밴이 6분의 1 정도 나온다."""
    pool = [(name, width, length) for name, width, length, weight in CAR_SIZES
            for _ in range(weight)]
    return pool[rng.randrange(len(pool))]


def car_ground_rect(zone: layout.ZoneLayout, index: int,
                    offset_x: float = 0.0, offset_y: float = 0.0,
                    yaw: float = 0.0, width_m: float = CAR_WIDTH_M,
                    length_m: float = CAR_LENGTH_M
                    ) -> list[tuple[float, float]]:
    """주차면 안에 세운 차량의 바닥 네 점을 구한다.

    `offset_x` 를 주면 차가 주차선 쪽으로 밀려 선다. 1.0 m 를 넘기면 옆 면을
    침범하기 시작하고, 그 장면이 4.3 (7)의 실험 대상이다.
    """
    polygon = zone.ground_polygon(index)
    center_x = sum(point[0] for point in polygon) / 4.0 + offset_x
    center_y = sum(point[1] for point in polygon) / 4.0 + offset_y
    half_w, half_l = width_m / 2.0, length_m / 2.0
    corners = [(-half_w, -half_l), (half_w, -half_l),
               (half_w, half_l), (-half_w, half_l)]
    cosine, sine = np.cos(yaw), np.sin(yaw)
    return [(center_x + x * cosine - y * sine,
             center_y + x * sine + y * cosine) for x, y in corners]


def _quad(points: list[tuple[float, float]]) -> np.ndarray:
    return np.array([[int(round(x)), int(round(y))] for x, y in points],
                    dtype=np.int32)


def _draw_slot_lines(canvas: np.ndarray, zone: layout.ZoneLayout) -> None:
    """주차선을 그린다. 선은 면 경계이므로 면 다각형 바깥에 놓인다."""
    for index in range(layout.BANK_SLOTS * 2):
        bank, column = divmod(index, layout.BANK_SLOTS)
        near = 0.0 if bank == 0 else layout.SLOT_DEPTH_M + layout.AISLE_WIDTH_M
        left = column * layout.SLOT_WIDTH_M
        right = left + layout.SLOT_WIDTH_M
        box = [(left, near), (right, near),
               (right, near + layout.SLOT_DEPTH_M),
               (left, near + layout.SLOT_DEPTH_M)]
        screen = homography.project_polygon(zone.coefficients, box)
        cv2.polylines(canvas, [_quad(screen)], True, LINE_COLOR, 3,
                      cv2.LINE_AA)


def _draw_slot_numbers(canvas: np.ndarray, zone: layout.ZoneLayout) -> None:
    """바닥에 찍힌 주차면 번호. 먼 뱅크는 작게 보인다."""
    for index in range(layout.BANK_SLOTS * 2):
        polygon = zone.ground_polygon(index)
        center = (sum(p[0] for p in polygon) / 4.0,
                  sum(p[1] for p in polygon) / 4.0 - 1.7)
        x, y = homography.project(zone.coefficients, center)
        scale = 0.9 if index < layout.BANK_SLOTS else 0.45
        cv2.putText(canvas, f"{index + 1:02d}", (int(x) - 14, int(y)),
                    cv2.FONT_HERSHEY_SIMPLEX, scale, (178, 180, 186),
                    2 if index < layout.BANK_SLOTS else 1, cv2.LINE_AA)


def _draw_car(canvas: np.ndarray, zone: layout.ZoneLayout,
              ground: list[tuple[float, float]],
              body: tuple[int, int, int]) -> None:
    """차체·지붕·앞유리를 세 겹으로 그린다.

    단색 사각형 하나만 그리면 색상 기반 탐지기가 너무 쉽게 맞힌다. 밝기가
    다른 면을 겹쳐 두면 실제 차량처럼 내부에 경계가 생기고, 형태학 연산을
    제대로 걸지 않은 탐지기는 한 대를 두 조각으로 쪼개 버린다.
    """
    screen = homography.project_polygon(zone.coefficients, ground)
    cv2.fillPoly(canvas, [_quad(screen)], body, cv2.LINE_AA)

    center_x = sum(point[0] for point in ground) / 4.0
    center_y = sum(point[1] for point in ground) / 4.0

    def shrink(scale_w, scale_l, shift):
        return [(center_x + (x - center_x) * scale_w,
                 center_y + (y - center_y) * scale_l + shift)
                for x, y in ground]

    roof = tuple(int(value * 0.86) for value in body)
    cv2.fillPoly(canvas, [_quad(homography.project_polygon(
        zone.coefficients, shrink(0.84, 0.44, -0.30)))], roof, cv2.LINE_AA)
    # 앞유리는 차체색과 무관하게 어두운 청회색으로 보인다.
    glass = tuple(int(value * 0.30 + shade)
                  for value, shade in zip(body, (46, 42, 38)))
    cv2.fillPoly(canvas, [_quad(homography.project_polygon(
        zone.coefficients, shrink(0.72, 0.20, 1.05)))], glass, cv2.LINE_AA)


def _apply_condition(canvas: np.ndarray, condition: str,
                     rng: random.Random) -> np.ndarray:
    """주간·야간·그림자 조건을 입힌다.

    야간은 전체를 어둡게 하고 조명 아래만 밝게 남긴다. 그림자는 기둥이나
    환기구가 만드는 띠로, 밝기만 떨어지고 색상은 그대로다. 이 차이가
    4.3 (8)의 그림자 억제가 가능한 근거다.
    """
    image = canvas.astype(np.float32)
    height, width = image.shape[:2]

    if condition == "NIGHT":
        image *= 0.34
        lamp = np.zeros((height, width), dtype=np.float32)
        for column in range(1, 5):
            cx = int(width * column / 5.0)
            cy = int(height * 0.62)
            cv2.ellipse(lamp, (cx, cy), (190, 96), 0, 0, 360, 1.0, -1)
        lamp = cv2.GaussianBlur(lamp, (0, 0), 70)
        image *= (1.0 + lamp[:, :, None] * 1.45)
        noise = np.random.default_rng(rng.randrange(1 << 30)).normal(
            0.0, 5.5, image.shape)
        image += noise
    elif condition == "SHADOW":
        band = np.ones((height, width), dtype=np.float32)
        # (1) 환기구나 램프 입구가 만드는 넓고 옅은 띠. 밝기 차가 작아
        #     배경 차분의 허용 범위 안에 들어온다. 눈에는 뚜렷하지만 탐지에는
        #     거의 영향을 주지 않는 쪽이 현장의 넓은 그림자에 가깝다.
        shift = rng.randint(-150, 150)
        corners = np.array([[220 + shift, 0], [700 + shift, 0],
                            [980 + shift, height], [420 + shift, height]],
                           dtype=np.int32)
        cv2.fillPoly(band, [corners], 0.86)
        # (2) 기둥이 만드는 그림자. 크기가 차량과 비슷해 넓이로 걸러 낼 수
        #     없다. 4.3 (8)의 오탐은 거의 전부 이 그림자에서 나온다.
        for _ in range(rng.randint(3, 5)):
            cx = rng.randint(140, width - 140)
            cy = rng.randint(200, height - 90)
            scale = (height - cy) / float(height) * 0.9 + 0.35
            cv2.ellipse(band, (cx, cy),
                        (int(78 * scale), int(118 * scale)),
                        rng.randint(-25, 25), 0, 360, 0.49, -1)
        band = cv2.GaussianBlur(band, (0, 0), 7)
        image *= band[:, :, None]

    return np.clip(image, 0, 255).astype(np.uint8)


def render_zone(zone: layout.ZoneLayout, occupied: list[int],
                condition: str = "DAY", seed: int = 0,
                straddle: dict[int, float] | None = None
                ) -> tuple[np.ndarray, dict[str, object]]:
    """구역 한 곳의 이미지와 정답을 만든다.

    `straddle` 은 {주차면 번호: 측면 밀림(m)} 이다. 1.2 m 를 주면 차의 한쪽
    바퀴가 옆 면으로 넘어간다.
    """
    rng = random.Random(seed)
    width, height = layout.IMAGE_SIZE
    canvas = np.zeros((height, width, 3), dtype=np.uint8)
    canvas[:, :] = ASPHALT
    grain = np.random.default_rng(seed).normal(0.0, 4.0, (height, width, 1))
    canvas = np.clip(canvas.astype(np.float32) + grain, 0, 255).astype(np.uint8)

    _draw_slot_lines(canvas, zone)
    _draw_slot_numbers(canvas, zone)

    shifts = straddle or {}
    vehicles: list[dict[str, object]] = []
    for index in sorted(occupied):
        offset_x = shifts.get(index, rng.uniform(-0.18, 0.18))
        offset_y = rng.uniform(-0.28, 0.28)
        yaw = rng.uniform(-0.035, 0.035) + (0.06 if index in shifts else 0.0)
        size_name, width_m, length_m = pick_size(rng)
        ground = car_ground_rect(zone, index, offset_x, offset_y, yaw,
                                 width_m, length_m)
        body = CAR_COLORS[rng.randrange(len(CAR_COLORS))]
        _draw_car(canvas, zone, ground, body)
        vehicles.append({
            "slot_index": index,
            "slot_code": zone.slots()[index].slot_code,
            "size": size_name,
            "width_m": width_m,
            "length_m": length_m,
            "offset_x_m": round(offset_x, 3),
            "ground": [[round(x, 3), round(y, 3)] for x, y in ground],
        })

    canvas = _apply_condition(canvas, condition, rng)
    truth = {
        "camera_id": zone.camera_id,
        "floor_no": zone.floor_no,
        "floor_label": zone.floor_label,
        "zone_code": zone.zone_code,
        "condition": condition,
        "seed": seed,
        "occupied_slots": [zone.slots()[index].slot_code
                           for index in sorted(occupied)],
        "straddle_slots": [zone.slots()[index].slot_code
                           for index in sorted(shifts)],
        "vehicles": vehicles,
    }
    return canvas, truth


def random_occupancy(rng: random.Random, rate: float) -> list[int]:
    """점유율을 대략 맞춘 무작위 주차면 조합."""
    total = layout.BANK_SLOTS * 2
    count = max(0, min(total, int(round(total * rate + rng.uniform(-1, 1)))))
    return sorted(rng.sample(range(total), count))
