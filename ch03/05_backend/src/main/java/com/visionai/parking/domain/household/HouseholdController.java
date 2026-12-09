package com.visionai.parking.domain.household;

import java.util.List;

import com.visionai.parking.common.ApiResponse;
import com.visionai.parking.common.BusinessException;
import com.visionai.parking.common.ErrorCode;
import com.visionai.parking.domain.household.dto.HouseholdResponse;
import com.visionai.parking.security.AppUserDetails;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 세대 정보 조회 API.
 *
 * <p>세대 목록 전체 조회는 관리사무소만 할 수 있다. 입주민에게 열어 주면
 * 단지 전체의 동호수와 주차 배정 대수를 긁어 갈 수 있다. 입주민은
 * {@code /me} 로 자기 세대만 본다.</p>
 */
@RestController
@RequestMapping("/api/v1/households")
public class HouseholdController {

    private final HouseholdRepository repository;

    public HouseholdController(HouseholdRepository repository) {
        this.repository = repository;
    }

    @GetMapping("/me")
    @PreAuthorize("hasAnyRole('RESIDENT', 'STAFF', 'ADMIN')")
    public ApiResponse<HouseholdResponse> mine(
            @AuthenticationPrincipal AppUserDetails user) {
        if (user.householdId() == null) {
            throw new BusinessException(ErrorCode.HOUSEHOLD_NOT_FOUND,
                    "세대가 지정되지 않은 계정입니다.");
        }
        return ApiResponse.ok(repository.findById(user.householdId())
                .map(HouseholdResponse::from)
                .orElseThrow(() -> new BusinessException(
                        ErrorCode.HOUSEHOLD_NOT_FOUND)));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('STAFF', 'ADMIN')")
    public ApiResponse<List<HouseholdResponse>> list(
            @RequestParam(required = false) String buildingNo) {
        List<Household> households = buildingNo == null
                ? repository.findAll()
                : repository.findByBuildingNoOrderByUnitNoAsc(buildingNo);
        return ApiResponse.ok(households.stream()
                .map(HouseholdResponse::from).toList());
    }
}
