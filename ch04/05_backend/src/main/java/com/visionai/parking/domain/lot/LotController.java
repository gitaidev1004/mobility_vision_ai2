package com.visionai.parking.domain.lot;

import com.visionai.parking.common.ApiResponse;
import com.visionai.parking.common.BusinessException;
import com.visionai.parking.common.ErrorCode;
import com.visionai.parking.domain.lot.dto.FloorResponse;
import com.visionai.parking.domain.lot.dto.ZoneResponse;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 주차장·층·구역 정보 관리 API(4.5 (1)). */
@RestController
@RequestMapping("/api/v1/lots")
public class LotController {

    private final ParkingLotRepository lotRepository;
    private final ParkingFloorRepository floorRepository;
    private final ParkingZoneRepository zoneRepository;

    public LotController(ParkingLotRepository lotRepository,
                         ParkingFloorRepository floorRepository,
                         ParkingZoneRepository zoneRepository) {
        this.lotRepository = lotRepository;
        this.floorRepository = floorRepository;
        this.zoneRepository = zoneRepository;
    }

    @GetMapping("/{lotId}/floors")
    public ApiResponse<List<FloorResponse>> floors(@PathVariable Long lotId) {
        return ApiResponse.ok(floorRepository.findByLotIdOrderByFloorNo(lotId)
                .stream()
                .map(floor -> new FloorResponse(floor.getId(),
                        floor.getFloorNo(), floor.getFloorLabel(),
                        floor.getTotalSlots()))
                .toList());
    }

    @GetMapping("/{lotId}/floors/{floorNo}/zones")
    public ApiResponse<List<ZoneResponse>> zones(@PathVariable Long lotId,
                                                 @PathVariable int floorNo) {
        ParkingFloor floor = floorRepository.findByLotIdAndFloorNo(lotId, floorNo)
                .orElseThrow(() -> new BusinessException(ErrorCode.LOT_NOT_FOUND));
        return ApiResponse.ok(zoneRepository.findByFloorIdOrderByZoneCode(floor.getId())
                .stream()
                .map(zone -> new ZoneResponse(zone.getId(), zone.getZoneCode(),
                        zone.getZoneName(), zone.getCameraId(), floorNo))
                .toList());
    }

    /**
     * 카메라를 교체한다.
     *
     * <p>카메라 ID 가 두 구역에 겹치면 AI 서버가 보낸 결과가 어느 구역의
     * 것인지 알 수 없게 된다. DB 의 uk_zone_camera 가 마지막 그물이지만,
     * 여기서 먼저 막아야 사람이 읽을 수 있는 메시지를 돌려줄 수 있다.</p>
     */
    @PutMapping("/{lotId}/zones/{zoneId}/camera")
    public ApiResponse<String> changeCamera(@PathVariable Long lotId,
                                            @PathVariable Long zoneId,
                                            @RequestParam String cameraId) {
        if (zoneRepository.existsByCameraId(cameraId)) {
            throw new BusinessException(ErrorCode.DUPLICATE_CAMERA,
                    "이미 다른 구역에 등록된 카메라다: " + cameraId);
        }
        ParkingZone zone = zoneRepository.findById(zoneId)
                .orElseThrow(() -> new BusinessException(ErrorCode.ZONE_NOT_FOUND));
        zone.changeCamera(cameraId);
        return ApiResponse.ok(cameraId,
                "카메라를 교체했다. AI 서버에서 기준점 네 개를 다시 찍어 재보정할 것.");
    }
}
