package com.visionai.parking.domain.vehicle;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.visionai.parking.common.BusinessException;
import com.visionai.parking.common.ErrorCode;
import com.visionai.parking.domain.user.AppUser;
import com.visionai.parking.domain.user.AppUserRepository;
import com.visionai.parking.domain.vehicle.dto.VehicleRequest;
import com.visionai.parking.domain.vehicle.dto.VehicleResponse;

/**
 * 차량 업무 서비스.
 *
 * <p>업무 규칙은 모두 이 계층에 모은다. 컨트롤러는 HTTP 변환만, 저장소는
 * 데이터 접근만 담당해야 테스트와 재사용이 쉬워진다.</p>
 */
@Service
@Transactional(readOnly = true)
public class VehicleService {

    private final VehicleRepository vehicleRepository;
    private final AppUserRepository userRepository;

    public VehicleService(VehicleRepository vehicleRepository,
                          AppUserRepository userRepository) {
        this.vehicleRepository = vehicleRepository;
        this.userRepository = userRepository;
    }

    /**
     * 차량을 등록한다.
     *
     * <p>차량번호를 정규화하고 형식을 검증한 뒤, 중복 여부까지 확인한다.
     * 쓰기 작업이므로 {@code readOnly = false} 트랜잭션으로 덮어쓴다.</p>
     */
    @Transactional
    public VehicleResponse register(VehicleRequest request) {
        String plateNumber = PlateNumbers.normalize(request.plateNumber());

        if (!PlateNumbers.isValid(plateNumber)) {
            throw new BusinessException(ErrorCode.INVALID_PLATE_NUMBER,
                    "차량번호 형식이 올바르지 않습니다: " + request.plateNumber());
        }
        if (vehicleRepository.existsByPlateNumber(plateNumber)) {
            throw new BusinessException(ErrorCode.DUPLICATE_PLATE_NUMBER,
                    "이미 등록된 차량번호입니다: " + plateNumber);
        }

        AppUser owner = findOwner(request.ownerLoginId());
        Vehicle vehicle = Vehicle.of(
                plateNumber,
                request.ownerName() != null ? request.ownerName()
                        : (owner != null ? owner.getUserName() : null),
                owner,
                request.usageType(),
                request.modelName(),
                request.color(),
                request.memo());

        return VehicleResponse.from(vehicleRepository.save(vehicle));
    }

    /** 식별자로 차량 한 건을 조회한다. */
    public VehicleResponse findById(Long vehicleId) {
        return VehicleResponse.from(getVehicle(vehicleId));
    }

    /** 차량번호로 차량을 조회한다. 입차 처리에서 가장 많이 쓰는 경로다. */
    public VehicleResponse findByPlateNumber(String plateNumber) {
        String normalized = PlateNumbers.normalize(plateNumber);
        Vehicle vehicle = vehicleRepository.findByPlateNumber(normalized)
                .orElseThrow(() -> new BusinessException(ErrorCode.VEHICLE_NOT_FOUND,
                        "등록되지 않은 차량입니다: " + normalized));
        return VehicleResponse.from(vehicle);
    }

    /** 차량번호 일부로 검색한다. 키워드가 없으면 전체 목록을 돌려준다. */
    public List<VehicleResponse> search(String keyword) {
        String normalized = (keyword == null || keyword.isBlank())
                ? null : PlateNumbers.normalize(keyword);
        return vehicleRepository.searchWithOwner(normalized).stream()
                .map(VehicleResponse::from)
                .toList();
    }

    /** 차량 정보를 수정한다. 차량번호는 변경하지 않는다. */
    @Transactional
    public VehicleResponse update(Long vehicleId, VehicleRequest request) {
        Vehicle vehicle = getVehicle(vehicleId);
        vehicle.update(request.ownerName(), request.usageType(),
                request.modelName(), request.color(), request.memo());

        AppUser owner = findOwner(request.ownerLoginId());
        if (owner != null) {
            vehicle.changeOwner(owner);
        }
        // 변경 감지(dirty checking)로 트랜잭션 종료 시 자동 반영된다.
        return VehicleResponse.from(vehicle);
    }

    /** 차량을 등록 해제한다(데이터는 남기고 상태만 바꾼다). */
    @Transactional
    public void unregister(Long vehicleId) {
        getVehicle(vehicleId).unregister();
    }

    /** 차량이 등록되어 있는지만 확인한다. AI 인식 결과 대조에 사용한다. */
    public boolean isRegistered(String plateNumber) {
        return vehicleRepository.existsByPlateNumber(
                PlateNumbers.normalize(plateNumber));
    }

    private Vehicle getVehicle(Long vehicleId) {
        return vehicleRepository.findById(vehicleId)
                .orElseThrow(() -> new BusinessException(ErrorCode.VEHICLE_NOT_FOUND,
                        "차량을 찾을 수 없습니다. id=" + vehicleId));
    }

    private AppUser findOwner(String loginId) {
        if (loginId == null || loginId.isBlank()) {
            return null;
        }
        return userRepository.findByLoginId(loginId)
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND,
                        "사용자를 찾을 수 없습니다: " + loginId));
    }
}
