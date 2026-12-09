"""주차면 점유 분석 API.

엔드포인트는 넷이다.

    POST /api/v1/occupancy/scan        이미지 한 장 분석
    POST /api/v1/occupancy/rescore     박스만으로 재채점(좌표 변경 후)
    POST /api/v1/occupancy/layout      주차면 배치 등록
    POST /api/v1/occupancy/calibrate   카메라 재보정(기준점 4점)

분석 결과를 DB 에 쓰지 않는다는 점이 중요하다. AI 서버는 "이 프레임에서
이 면이 이만큼 덮였다"까지만 말하고, 그 값을 믿고 상태를 바꿀지는 업무
서버가 정한다. 분석 서버가 업무 DB 를 직접 건드리기 시작하면 모델을 바꿀
때마다 업무 규칙이 함께 흔들린다.
"""
from __future__ import annotations

from datetime import datetime, timezone

from fastapi import APIRouter, Depends, File, Form, UploadFile

from ..schemas import (CalibrationRequest, CalibrationResponse, LayoutRequest,
                       ScanRequest, ScanResponse, ScanSummary, SlotResult,
                       VehicleBoxOut)
from ..services.layout_service import LayoutService, ZoneLayout
from ..services.scan_service import ScanOutcome, ScanService
from ..vision.occupancy import SlotShape, occupancy_rate
from ..vision.plate_link import plate_rate
from ..vision.slot_layout import ZONE_GROUND_REFS

router = APIRouter(prefix="/api/v1/occupancy", tags=["occupancy"])


def get_scan_service() -> ScanService:     # main.py 가 덮어쓴다
    raise NotImplementedError


def get_layout() -> LayoutService:
    raise NotImplementedError


def to_response(outcome: ScanOutcome, layout: LayoutService) -> ScanResponse:
    """내부 결과 객체를 응답 모델로 옮긴다."""
    shapes = {shape.slot_code: shape
              for shape in layout.zone_of(outcome.camera_id).slots}
    occupant_by_code = {item.slot_code: item for item in outcome.occupants}

    slots: list[SlotResult] = []
    for reading in outcome.readings:
        occupant = occupant_by_code.get(reading.slot_code)
        shape = shapes.get(reading.slot_code)
        vehicle = (outcome.vehicles[reading.vehicle_index]
                   if 0 <= reading.vehicle_index < len(outcome.vehicles)
                   else None)
        slots.append(SlotResult(
            slot_code=reading.slot_code,
            slot_type=shape.slot_type if shape else "NORMAL",
            state=reading.state.value,
            raw_ioa=round(reading.raw_ioa, 4),
            ioa=round(reading.effective_ioa, 4),
            straddling=reading.straddling,
            merged=reading.merged,
            detect_confidence=vehicle.confidence if vehicle else None,
            plate_number=(occupant.plate_number or None) if occupant else None,
            plate_confidence=round(occupant.score, 4)
            if occupant and occupant.plate_number else None,
            plate_decision=(occupant.decision or None) if occupant else None,
            note=(occupant.note or None) if occupant else None,
        ))

    counts = outcome.counts
    return ScanResponse(
        scan_id=outcome.scan_id,
        camera_id=outcome.camera_id,
        floor_no=outcome.floor_no,
        zone_code=outcome.zone_code,
        captured_at=outcome.captured_at,
        scanned_at=outcome.scanned_at,
        elapsed_ms=outcome.elapsed_ms,
        model_name=outcome.model_name,
        image_path=outcome.image_path,
        summary=ScanSummary(
            slot_count=counts.get("total", 0),
            occupied=counts.get("occupied", 0),
            free=counts.get("free", 0),
            uncertain=counts.get("uncertain", 0),
            straddling=counts.get("straddling", 0),
            occupancy_rate=round(occupancy_rate(counts), 4),
            plate_rate=round(plate_rate(outcome.plate_counts), 4),
        ),
        slots=slots,
        vehicles=[VehicleBoxOut(x1=box.rect[0], y1=box.rect[1],
                                x2=box.rect[2], y2=box.rect[3],
                                confidence=box.confidence)
                  for box in outcome.vehicles],
    )


@router.post("/scan", response_model=ScanResponse)
async def scan(camera_id: str = Form(...),
               condition: str = Form("DAY"),
               captured_at: datetime | None = Form(None),
               save_image: bool = Form(False),
               image: UploadFile = File(...),
               service: ScanService = Depends(get_scan_service),
               layout: LayoutService = Depends(get_layout)) -> ScanResponse:
    """주차장 이미지 한 장을 분석해 면별 점유 상태를 돌려준다."""
    payload = await image.read()
    decoded = service.decode(payload)
    outcome = service.analyze(camera_id, decoded,
                              captured_at or datetime.now(timezone.utc),
                              condition, plates=None, save_image=save_image)
    return to_response(outcome, layout)


@router.post("/rescore", response_model=ScanResponse)
def rescore(request: ScanRequest,
            service: ScanService = Depends(get_scan_service),
            layout: LayoutService = Depends(get_layout)) -> ScanResponse:
    """차량 박스만으로 다시 채점한다. 면 좌표를 고친 뒤에 쓴다."""
    boxes = [(box.x1, box.y1, box.x2, box.y2) for box in request.vehicles]
    outcome = service.rescore(request.camera_id, boxes, request.captured_at)
    return to_response(outcome, layout)


@router.post("/layout")
def register_layout(request: LayoutRequest,
                    layout: LayoutService = Depends(get_layout)) -> dict:
    """주차면 배치를 통째로 등록한다."""
    zones = [
        ZoneLayout(
            camera_id=zone.camera_id,
            floor_no=zone.floor_no,
            zone_code=zone.zone_code,
            slots=[SlotShape(slot_code=slot.slot_code,
                             polygon=[tuple(point) for point in slot.polygon],
                             slot_type=slot.slot_type,
                             floor_no=zone.floor_no,
                             zone_code=zone.zone_code)
                   for slot in zone.slots],
        )
        for zone in request.zones
    ]
    count = layout.replace(request.lot_code,
                           (request.image_width, request.image_height), zones)
    return {"lot_code": request.lot_code, "camera_count": len(zones),
            "slot_count": count}


@router.post("/calibrate", response_model=CalibrationResponse)
def calibrate(request: CalibrationRequest,
              layout: LayoutService = Depends(get_layout),
              service: ScanService = Depends(get_scan_service)
              ) -> CalibrationResponse:
    """카메라를 옮긴 뒤 기준점 네 개만 다시 받아 면 좌표를 재계산한다."""
    error = layout.recalibrate(request.camera_id, request.image_refs,
                               ZONE_GROUND_REFS)
    # 좌표가 바뀌었으므로 연속 프레임 계산을 처음부터 다시 한다. 옛 좌표로
    # 쌓은 확정 상태를 그대로 쓰면 첫 몇 프레임이 엉뚱하게 나온다.
    service.reset_tracker(request.camera_id)
    zone = layout.zone_of(request.camera_id)
    return CalibrationResponse(
        camera_id=request.camera_id,
        reprojection_error_px=round(error, 4),
        slot_count=len(zone.slots),
        updated_at=zone.updated_at,
    )
