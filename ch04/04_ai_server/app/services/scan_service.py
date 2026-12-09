"""주차장 이미지 한 장을 분석해 면별 점유 결과를 만든다.

이 모듈이 AI 서버의 심장이다. 순서는 아래 하나뿐이고, 순서를 바꾸면 안 된다.

    1) 배경 등록      — 카메라별 빈 주차장 기준 이미지
    2) 차량 탐지      — 번호판은 쳐다보지도 않는다
    3) 면별 IoA 계산  — 주차면 다각형 ∩ 차량 박스
    4) 상태 판정      — 임계값 두 개 + 선 침범 조정
    5) 히스테리시스   — 연속 N 프레임 확정
    6) 번호판 결합    — **맨 마지막에**, 상태를 바꾸지 않고 덧붙이기만

6번이 맨 끝인 것이 이 장의 핵심 설계다. 번호판 인식이 통째로 실패해도
1~5번의 결과, 곧 잔여 공간 안내는 아무 영향을 받지 않는다.
"""

from __future__ import annotations

import os
import time
import uuid
from dataclasses import dataclass, field
from datetime import datetime, timedelta, timezone

import cv2
import numpy as np

from ..config import Settings
from ..errors import AnalysisError, OccupancyError
from ..vision.detect_vehicle import (BlobDetectorConfig, BlobVehicleDetector,
                                     VehicleBox, YoloVehicleDetector)
from ..vision.occupancy import (HysteresisTracker, OccupancyThresholds,
                                SlotState, evaluate_scan, occupancy_rate,
                                summarize)
from ..vision.plate_link import PlateDetection, link, plate_rate
from ..vision.plate_link import summarize as summarize_plates
from .layout_service import LayoutService


@dataclass
class ScanOutcome:
    """분석 한 번의 결과. 라우터가 응답 모델로 옮긴다."""

    scan_id: str
    camera_id: str
    floor_no: int
    zone_code: str
    captured_at: datetime
    scanned_at: datetime
    elapsed_ms: int
    model_name: str
    image_path: str | None
    readings: list = field(default_factory=list)
    occupants: list = field(default_factory=list)
    vehicles: list[VehicleBox] = field(default_factory=list)
    counts: dict = field(default_factory=dict)
    plate_counts: dict = field(default_factory=dict)
    confirmed: dict = field(default_factory=dict)


class ScanService:
    """카메라별 탐지기·배경·히스테리시스 상태를 들고 있는 분석기."""

    def __init__(self, settings: Settings, layout: LayoutService):
        self.settings = settings
        self.layout = layout
        self.thresholds = OccupancyThresholds(
            occupied_ioa=settings.occupied_ioa,
            free_ioa=settings.free_ioa,
            straddle_ioa=settings.straddle_ioa,
            confirm_frames=settings.confirm_frames,
        )
        self.thresholds.validate()
        self._detector = self._build_detector()
        self._backgrounds: dict[str, np.ndarray] = {}
        # 카메라마다 히스테리시스를 따로 둔다. 한 카메라가 멈춰도 다른
        # 카메라의 연속 프레임 계산이 끊기지 않는다.
        self._trackers: dict[str, HysteresisTracker] = {}
        self._last_scan: dict[str, datetime] = {}

    # ---- 준비 ------------------------------------------------------------
    def _build_detector(self):
        if self.settings.detector == "yolo":
            return YoloVehicleDetector(self.settings.yolo_weights,
                                       self.settings.detect_confidence)
        return BlobVehicleDetector(BlobDetectorConfig(
            suppress_shadow=self.settings.suppress_shadow))

    @property
    def model_name(self) -> str:
        if self.settings.detector == "yolo":
            return f"yolo11:{os.path.basename(self.settings.yolo_weights)}"
        return "blob-bgdiff" + ("+shadow" if self.settings.suppress_shadow
                                else "")

    def background_of(self, camera_id: str, condition: str = "DAY"):
        """카메라·조명 조건별 기준 이미지를 캐시에서 꺼낸다."""
        key = f"{camera_id}:{condition}"
        if key in self._backgrounds:
            return self._backgrounds[key]
        zone = self.layout.zone_of(camera_id)
        name = (f"{'B' + str(zone.floor_no)}_{zone.zone_code}_"
                f"{condition}.png")
        path = os.path.join(self.settings.background_dir, name)
        image = cv2.imread(path)
        if image is None:
            raise AnalysisError(
                OccupancyError.BACKGROUND_MISSING,
                f"기준 이미지가 없다: {name}. 빈 주차장 화면을 먼저 등록한다.",
                503)
        self._backgrounds[key] = image
        return image

    # ---- 입력 검증 --------------------------------------------------------
    def decode(self, payload: bytes) -> np.ndarray:
        """업로드된 바이트를 이미지로 푼다."""
        if len(payload) > self.settings.max_image_bytes:
            raise AnalysisError(
                OccupancyError.IMAGE_TOO_LARGE,
                f"이미지가 너무 크다({len(payload):,}바이트). "
                f"카메라 쪽에서 해상도를 낮춰 보낸다.", 413)
        buffer = np.frombuffer(payload, dtype=np.uint8)
        image = cv2.imdecode(buffer, cv2.IMREAD_COLOR)
        if image is None:
            raise AnalysisError(
                OccupancyError.IMAGE_DECODE_FAILED,
                "이미지를 디코딩하지 못했다. 전송 중 잘렸을 수 있다.")
        return image

    def _guard_duplicate(self, camera_id: str, captured_at: datetime) -> None:
        """같은 프레임이 두 번 들어오는 것을 막는다.

        카메라 쪽 재전송이나 네트워크 중복으로 같은 시각의 프레임이 두 번
        들어오면, 히스테리시스가 한 프레임을 두 번 세어 상태가 실제보다 빨리
        바뀐다. 3프레임 확정이 사실상 2프레임이 되는 셈이다.
        """
        previous = self._last_scan.get(camera_id)
        if previous is None:
            return
        gap = (captured_at - previous).total_seconds() * 1000.0
        if 0 <= gap < self.settings.min_scan_interval_ms:
            raise AnalysisError(
                OccupancyError.DUPLICATE_SCAN,
                f"{camera_id} 의 직전 스캔과 {gap:.0f} ms 차이다. "
                f"{self.settings.min_scan_interval_ms} ms 미만은 중복으로 본다.",
                409)
        if gap < 0:
            raise AnalysisError(
                OccupancyError.DUPLICATE_SCAN,
                f"{camera_id} 에서 과거 시각의 프레임이 들어왔다. "
                "카메라 시계를 확인한다.", 409)

    # ---- 분석 ------------------------------------------------------------
    def analyze(self, camera_id: str, image: np.ndarray,
                captured_at: datetime | None = None,
                condition: str = "DAY",
                plates: list[PlateDetection] | None = None,
                save_image: bool = False) -> ScanOutcome:
        """이미지 한 장을 분석한다."""
        if not self.layout.loaded:
            raise AnalysisError(OccupancyError.LAYOUT_NOT_LOADED,
                                "주차면 배치가 등록되지 않았다.", 503)
        zone = self.layout.zone_of(camera_id)
        captured_at = captured_at or datetime.now(timezone.utc)
        self._guard_duplicate(camera_id, captured_at)

        width, height = self.layout.image_size
        if width and (image.shape[1], image.shape[0]) != (width, height):
            raise AnalysisError(
                OccupancyError.SIZE_MISMATCH,
                f"배치는 {width}x{height} 기준인데 이미지는 "
                f"{image.shape[1]}x{image.shape[0]} 다. 좌표가 어긋난다.")

        started = time.perf_counter()
        try:
            if isinstance(self._detector, BlobVehicleDetector):
                self._detector.set_background(
                    self.background_of(camera_id, condition))
            vehicles = self._detector.detect(image)
        except AnalysisError:
            raise
        except Exception as error:                        # pragma: no cover
            raise AnalysisError(OccupancyError.DETECTOR_FAILED,
                                f"차량 탐지에 실패했다: {error}", 500) from error

        readings = evaluate_scan(zone.slots, [box.rect for box in vehicles],
                                 self.thresholds)
        tracker = self._trackers.setdefault(
            camera_id, HysteresisTracker(thresholds=self.thresholds))
        confirmed = tracker.feed(readings)

        # 히스테리시스를 통과한 확정 상태를 판정 결과에 되돌려 넣는다.
        # 안내 화면은 언제나 확정 상태를 봐야 한다.
        for reading in readings:
            reading.state = confirmed.get(reading.slot_code, reading.state)

        occupants = link(zone.slots, readings, plates or [])
        elapsed_ms = int((time.perf_counter() - started) * 1000)
        self._last_scan[camera_id] = captured_at

        image_path = None
        if save_image:
            image_path = self._store(camera_id, captured_at, image)

        return ScanOutcome(
            scan_id=uuid.uuid4().hex[:16],
            camera_id=camera_id,
            floor_no=zone.floor_no,
            zone_code=zone.zone_code,
            captured_at=captured_at,
            scanned_at=datetime.now(timezone.utc),
            elapsed_ms=elapsed_ms,
            model_name=self.model_name,
            image_path=image_path,
            readings=readings,
            occupants=occupants,
            vehicles=vehicles,
            counts=summarize(readings),
            plate_counts=summarize_plates(occupants),
            confirmed=confirmed,
        )

    def rescore(self, camera_id: str, boxes: list[tuple],
                captured_at: datetime) -> ScanOutcome:
        """이미지 없이 차량 박스만으로 다시 채점한다.

        카메라를 옮겨 면 좌표를 고치면, 그 전에 쌓인 스캔의 IoA 는 옛 좌표
        기준이라 쓸 수 없다. 차량 박스는 그대로 유효하므로 박스만 다시 넣어
        새 좌표로 채점한다. 이미지를 다시 보내지 않아도 된다.
        """
        zone = self.layout.zone_of(camera_id)
        readings = evaluate_scan(zone.slots, boxes, self.thresholds)
        occupants = link(zone.slots, readings, [])
        return ScanOutcome(
            scan_id=uuid.uuid4().hex[:16],
            camera_id=camera_id,
            floor_no=zone.floor_no,
            zone_code=zone.zone_code,
            captured_at=captured_at,
            scanned_at=datetime.now(timezone.utc),
            elapsed_ms=0,
            model_name=self.model_name + "+rescore",
            image_path=None,
            readings=readings,
            occupants=occupants,
            vehicles=[],
            counts=summarize(readings),
            plate_counts=summarize_plates(occupants),
            confirmed={r.slot_code: r.state for r in readings},
        )

    def _store(self, camera_id: str, captured_at: datetime,
               image: np.ndarray) -> str:
        """분석한 이미지를 날짜별 폴더에 남긴다.

        전부 남기면 디스크가 금방 찬다. 보관 기간은 14일로 두고, 분쟁이
        생긴 면만 따로 복사해 둔다(4.4 (4)).
        """
        folder = os.path.join(self.settings.output_dir,
                              captured_at.strftime("%Y%m%d"))
        os.makedirs(folder, exist_ok=True)
        name = f"{camera_id}_{captured_at.strftime('%H%M%S')}.jpg"
        path = os.path.join(folder, name)
        cv2.imwrite(path, image, [cv2.IMWRITE_JPEG_QUALITY, 82])
        return path

    def purge(self, days: int = 14) -> int:
        """보관 기간이 지난 분석 이미지를 지운다."""
        cutoff = datetime.now(timezone.utc) - timedelta(days=days)
        removed = 0
        root = self.settings.output_dir
        if not os.path.isdir(root):
            return 0
        for name in sorted(os.listdir(root)):
            try:
                day = datetime.strptime(name, "%Y%m%d").replace(
                    tzinfo=timezone.utc)
            except ValueError:
                continue
            if day >= cutoff:
                continue
            folder = os.path.join(root, name)
            for file_name in os.listdir(folder):
                os.remove(os.path.join(folder, file_name))
                removed += 1
            os.rmdir(folder)
        return removed

    def rate_of(self, outcome: ScanOutcome) -> tuple[float, float]:
        """점유율과 번호 확보율을 함께 돌려준다."""
        return occupancy_rate(outcome.counts), plate_rate(outcome.plate_counts)

    def reset_tracker(self, camera_id: str) -> None:
        """카메라 점검 뒤 히스테리시스를 초기화한다."""
        self._trackers.pop(camera_id, None)
        self._last_scan.pop(camera_id, None)

    def state_of(self, camera_id: str, slot_code: str) -> SlotState:
        tracker = self._trackers.get(camera_id)
        return tracker.state_of(slot_code) if tracker else SlotState.FREE
