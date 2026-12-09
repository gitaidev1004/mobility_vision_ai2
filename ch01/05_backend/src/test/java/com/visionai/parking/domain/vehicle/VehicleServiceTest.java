package com.visionai.parking.domain.vehicle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;

import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.visionai.parking.common.BusinessException;
import com.visionai.parking.common.ErrorCode;
import com.visionai.parking.domain.user.AppUserRepository;
import com.visionai.parking.domain.vehicle.dto.VehicleRequest;
import com.visionai.parking.domain.vehicle.dto.VehicleResponse;

/**
 * 차량 서비스 단위 테스트.
 *
 * <p>데이터베이스 없이 저장소를 가짜 객체(mock)로 대체하여, 업무 규칙만
 * 빠르게 검증한다. 실제 연동 테스트는 2장 이후 통합 테스트에서 다룬다.</p>
 */
@ExtendWith(MockitoExtension.class)
class VehicleServiceTest {

    @Mock
    private VehicleRepository vehicleRepository;

    @Mock
    private AppUserRepository userRepository;

    @InjectMocks
    private VehicleService vehicleService;

    @Test
    @DisplayName("차량번호를 정규화하여 등록한다")
    void registerNormalizesPlateNumber() {
        VehicleRequest request = new VehicleRequest(
                " 12-가-3456 ", "이입주", null, null, "아반떼", "흰색", null);

        given(vehicleRepository.existsByPlateNumber("12가3456")).willReturn(false);
        given(vehicleRepository.save(any(Vehicle.class)))
                .willAnswer(invocation -> invocation.getArgument(0));

        VehicleResponse response = vehicleService.register(request);

        assertThat(response.plateNumber()).isEqualTo("12가3456");
        assertThat(response.usageType()).isEqualTo(VehicleUsage.PRIVATE);
        assertThat(response.usageLabel()).isEqualTo("자가용");
    }

    @Test
    @DisplayName("형식이 틀린 차량번호는 등록을 거부한다")
    void registerRejectsInvalidPlateNumber() {
        VehicleRequest request = new VehicleRequest(
                "12가345", null, null, null, null, null, null);

        assertThatThrownBy(() -> vehicleService.register(request))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).errorCode())
                .isEqualTo(ErrorCode.INVALID_PLATE_NUMBER);
    }

    @Test
    @DisplayName("이미 등록된 차량번호는 중복 오류를 낸다")
    void registerRejectsDuplicate() {
        VehicleRequest request = new VehicleRequest(
                "12가3456", null, null, null, null, null, null);
        given(vehicleRepository.existsByPlateNumber("12가3456")).willReturn(true);

        assertThatThrownBy(() -> vehicleService.register(request))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).errorCode())
                .isEqualTo(ErrorCode.DUPLICATE_PLATE_NUMBER);
    }

    @Test
    @DisplayName("등록되지 않은 차량번호 조회는 404 오류로 이어진다")
    void findByPlateNumberThrowsWhenMissing() {
        given(vehicleRepository.findByPlateNumber(anyString()))
                .willReturn(Optional.empty());

        assertThatThrownBy(() -> vehicleService.findByPlateNumber("99주1004"))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).errorCode())
                .isEqualTo(ErrorCode.VEHICLE_NOT_FOUND);
    }

    @Test
    @DisplayName("렌터카 번호판은 사용 구분을 RENTAL 로 추정한다")
    void registerDetectsRentalUsage() {
        VehicleRequest request = new VehicleRequest(
                "78허5678", "렌터카", null, null, "K5", "은색", null);

        given(vehicleRepository.existsByPlateNumber("78허5678")).willReturn(false);
        given(vehicleRepository.save(any(Vehicle.class)))
                .willAnswer(invocation -> invocation.getArgument(0));

        VehicleResponse response = vehicleService.register(request);

        assertThat(response.usageType()).isEqualTo(VehicleUsage.RENTAL);
        assertThat(response.usageLabel()).isEqualTo("렌터카");
    }
}
