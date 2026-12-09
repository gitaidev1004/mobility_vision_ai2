package com.visionai.parking.domain.visit;

import java.io.IOException;

import com.visionai.parking.common.ApiResponse;
import com.visionai.parking.common.BusinessException;
import com.visionai.parking.common.ErrorCode;
import com.visionai.parking.domain.visit.dto.EntryResult;
import com.visionai.parking.domain.visit.dto.ManualConfirmCommand;
import com.visionai.parking.security.AppUserDetails;

import jakarta.validation.Valid;

import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * 출입구 단말이 부르는 입차 확인 API.
 *
 * <p>입주민 권한으로는 부를 수 없다. 이 경로를 열어 두면 아무 사진이나
 * 올려 '이 번호가 등록 차량인지'를 확인할 수 있고, 그것만으로도 단지의
 * 차량 목록을 하나씩 떠보는 수단이 된다.</p>
 */
@RestController
@RequestMapping("/api/v1/entries")
public class VisitEntryController {

    private final VisitEntryService entryService;

    public VisitEntryController(VisitEntryService entryService) {
        this.entryService = entryService;
    }

    /** 사진 한 장으로 입차를 판정한다. */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('STAFF', 'ADMIN')")
    public ApiResponse<EntryResult> verify(
            @AuthenticationPrincipal AppUserDetails staff,
            @RequestParam String gateCode,
            @RequestPart("image") MultipartFile image) {
        if (image.isEmpty()) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST,
                    "입차 사진이 비어 있습니다.");
        }
        try {
            EntryResult result = entryService.verify(staff, gateCode, image.getBytes());
            return ApiResponse.ok(result, result.reason());
        } catch (IOException ex) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST,
                    "사진을 읽지 못했습니다.", ex);
        }
    }

    /** 관리자가 번호를 손으로 고쳐 다시 판정한다. */
    @PostMapping("/manual")
    @PreAuthorize("hasAnyRole('STAFF', 'ADMIN')")
    public ApiResponse<EntryResult> manual(
            @AuthenticationPrincipal AppUserDetails staff,
            @Valid @RequestBody ManualConfirmCommand command) {
        EntryResult result = entryService.confirmManually(
                staff, command.gateCode(), command.plateNumber(), command.alertId());
        return ApiResponse.ok(result, result.reason());
    }
}
