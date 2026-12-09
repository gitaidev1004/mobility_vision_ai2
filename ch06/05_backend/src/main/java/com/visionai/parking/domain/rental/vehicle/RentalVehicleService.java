package com.visionai.parking.domain.rental.vehicle;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.visionai.parking.common.BusinessException;
import com.visionai.parking.common.CommonErrorCode;
import com.visionai.parking.domain.rental.RentalErrorCode;
import com.visionai.parking.domain.rental.vehicle.dto.VehicleRequest;
import com.visionai.parking.domain.rental.vehicle.dto.VehicleResponse;
import com.visionai.parking.domain.vehicle.PlateNumbers;

/**
 * 차량 등록·조회 서비스.
 */
@Service
@Transactional(readOnly = true)
public class RentalVehicleService {

    private final RentalVehicleRepository repository;

    public RentalVehicleService(RentalVehicleRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public VehicleResponse register(VehicleRequest request) {
        String normalized = PlateNumbers.normalize(request.plateNumber());
        if (repository.existsByPlateNumber(normalized)) {
            throw new BusinessException(CommonErrorCode.DUPLICATE_PLATE_NUMBER,
                    "이미 등록된 차량번호다: " + normalized);
        }
        RentalVehicle vehicle = new RentalVehicle(request.plateNumber(),
                request.modelName(), request.grade(), request.modelYear(),
                request.odometerKm());
        return VehicleResponse.of(repository.save(vehicle));
    }

    public List<VehicleResponse> findAll() {
        return repository.findAll().stream().map(VehicleResponse::of).toList();
    }

    public List<VehicleResponse> findAvailable() {
        return repository.findByStatus(VehicleStatus.AVAILABLE).stream()
                .map(VehicleResponse::of).toList();
    }

    public VehicleResponse findByPlate(String plateNumber) {
        return VehicleResponse.of(getByPlate(plateNumber));
    }

    public RentalVehicle getByPlate(String plateNumber) {
        String normalized = PlateNumbers.normalize(plateNumber);
        return repository.findByPlateNumber(normalized)
                .orElseThrow(() -> new BusinessException(
                        RentalErrorCode.RENTAL_VEHICLE_NOT_FOUND,
                        "등록되지 않은 차량번호다: " + normalized));
    }

    public RentalVehicle getById(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new BusinessException(
                        RentalErrorCode.RENTAL_VEHICLE_NOT_FOUND,
                        "차량을 찾을 수 없다: " + id));
    }

    /**
     * 번호가 한 글자만 다른 보유 차량을 찾는다.
     *
     * <p>확인 요청 화면에서 "현장에 서 있는 차가 혹시 이 차인가"를 제시하는 데
     * 쓴다. 담당자가 직접 명부를 뒤지는 시간을 없애 준다.</p>
     */
    public List<VehicleResponse> findOneCharNeighbours(String plateNumber) {
        String target = PlateNumbers.core(plateNumber);
        return repository.findSameLengthCandidates(target.length(), target).stream()
                .filter(vehicle -> differsByOne(target, vehicle.getPlateNumber()))
                .map(VehicleResponse::of)
                .toList();
    }

    private boolean differsByOne(String left, String right) {
        if (left.length() != right.length()) {
            return false;
        }
        int diff = 0;
        for (int index = 0; index < left.length(); index++) {
            if (left.charAt(index) != right.charAt(index) && ++diff > 1) {
                return false;
            }
        }
        return diff == 1;
    }

    @Transactional
    public void changeStatus(Long vehicleId, VehicleStatus status) {
        getById(vehicleId).changeStatus(status);
    }
}
