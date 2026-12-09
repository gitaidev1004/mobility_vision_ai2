package com.visionai.parking.domain.parking.session;

import java.net.URI;
import java.util.List;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.visionai.parking.common.ApiResponse;
import com.visionai.parking.domain.parking.session.dto.EntryRequest;
import com.visionai.parking.domain.parking.session.dto.ExitRequest;
import com.visionai.parking.domain.parking.session.dto.FeePreview;
import com.visionai.parking.domain.parking.session.dto.PlateCorrectionRequest;
import com.visionai.parking.domain.parking.session.dto.SessionResponse;

/**
 * 주차 세션 REST API.
 *
 * <p>입차와 출차를 각각 POST 로 둔다. 하나의 엔드포인트에 event_type 을 받아
 * 분기하는 방식도 가능하지만, 두 동작은 필요한 입력도 실패 사유도 전혀
 * 다르다. 나눠 두면 검증 애너테이션과 응답 코드를 각각에 맞게 줄 수 있다.</p>
 */
@RestController
@RequestMapping("/api/v1/parking/sessions")
public class ParkingSessionController {

    private final ParkingSessionService sessionService;

    public ParkingSessionController(ParkingSessionService sessionService) {
        this.sessionService = sessionService;
    }

    /** 입차 등록. 성공 시 201 과 생성된 세션 주소를 돌려준다. */
    @PostMapping("/entry")
    public ResponseEntity<ApiResponse<SessionResponse>> enter(
            @Valid @RequestBody EntryRequest request) {
        SessionResponse saved = sessionService.enter(request);
        return ResponseEntity
                .created(URI.create("/api/v1/parking/sessions/" + saved.sessionId()))
                .body(ApiResponse.ok(saved, "입차 처리했습니다."));
    }

    /** 출차 등록과 요금 확정. */
    @PostMapping("/exit")
    public ApiResponse<SessionResponse> exit(@Valid @RequestBody ExitRequest request) {
        return ApiResponse.ok(sessionService.exit(request), "출차 처리했습니다.");
    }

    /** 출차 전 예상 금액 조회. */
    @GetMapping("/preview")
    public ApiResponse<FeePreview> preview(
            @RequestParam Long lotId,
            @RequestParam String plateNumber,
            @RequestParam(required = false) List<String> discountCodes) {
        return ApiResponse.ok(
                sessionService.preview(lotId, plateNumber, discountCodes));
    }

    /** 현재 주차 중인 차량 목록. */
    @GetMapping("/parked")
    public ApiResponse<List<SessionResponse>> parked(@RequestParam Long lotId) {
        return ApiResponse.ok(sessionService.parkedNow(lotId));
    }

    /** 최근 입·출차 이벤트 목록. 대시보드가 주기적으로 부른다. */
    @GetMapping("/recent")
    public ApiResponse<List<SessionResponse>> recent(
            @RequestParam Long lotId,
            @RequestParam(defaultValue = "20") int limit) {
        return ApiResponse.ok(sessionService.recentEvents(lotId, limit));
    }

    /** 차량번호로 주차 이력 조회. */
    @GetMapping("/history")
    public ApiResponse<List<SessionResponse>> history(
            @RequestParam String plateNumber,
            @RequestParam(defaultValue = "10") int limit) {
        return ApiResponse.ok(sessionService.historyOf(plateNumber, limit));
    }

    /** 주차 세션 상세. */
    @GetMapping("/{sessionId}")
    public ApiResponse<SessionResponse> findOne(@PathVariable Long sessionId) {
        return ApiResponse.ok(sessionService.findById(sessionId));
    }

    /** 차량번호 수동 수정. 일부만 바꾸므로 PATCH 를 쓴다. */
    @PatchMapping("/{sessionId}/plate")
    public ApiResponse<SessionResponse> correctPlate(
            @PathVariable Long sessionId,
            @Valid @RequestBody PlateCorrectionRequest request) {
        return ApiResponse.ok(
                sessionService.correctPlate(sessionId, request.plateNumber(),
                        request.reason()),
                "차량번호를 수정했습니다.");
    }
}
