package com.visionai.parking.domain.resident;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import com.visionai.parking.common.BusinessException;
import com.visionai.parking.common.ErrorCode;
import com.visionai.parking.domain.household.HouseholdRepository;
import com.visionai.parking.domain.resident.dto.VehicleRegisterCommand;
import com.visionai.parking.domain.resident.dto.VehicleResponse;
import com.visionai.parking.domain.vehicle.PlateNumbers;
import com.visionai.parking.domain.visit.AuditAction;
import com.visionai.parking.domain.visit.VisitAuditService;
import com.visionai.parking.security.AppUserDetails;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 입주민 차량의 등록·변경·삭제.
 *
 * <p>같은 번호를 다시 등록하는 경우를 세 갈래로 나눈다. 이 분기가
 * 실제 운영에서 가장 많은 문의를 만든 자리다.</p>
 *
 * <ol>
 *   <li>우리 세대가 전에 등록했다 해제한 번호 → 되살린다</li>
 *   <li>다른 세대가 지금 쓰고 있는 번호 → 거부한다</li>
 *   <li>아무도 안 쓰는 번호 → 새로 만든다</li>
 * </ol>
 *
 * <p>1번을 새 행으로 만들면 해제·등록을 반복한 세대의 차량 목록에
 * 같은 번호가 여러 줄 쌓인다. 2번을 허용하면 아랫집 차가 우리 세대
 * 차로 잡혀 방문 예약 집계가 틀어진다.</p>
 */
@Service
public class ResidentVehicleService {

    private final ResidentVehicleRepository repository;
    private final HouseholdRepository householdRepository;
    private final VisitAuditService auditService;

    public ResidentVehicleService(ResidentVehicleRepository repository,
                                  HouseholdRepository householdRepository,
                                  VisitAuditService auditService) {
        this.repository = repository;
        this.householdRepository = householdRepository;
        this.auditService = auditService;
    }

    /** 내 세대의 차량 목록. */
    @Transactional(readOnly = true)
    public List<VehicleResponse> listMine(AppUserDetails user) {
        Long householdId = requireHousehold(user);
        return repository.findByHouseholdIdAndStatus(householdId, VehicleStatus.ACTIVE)
                .stream().map(VehicleResponse::from).toList();
    }

    /** 차량을 등록한다. */
    @Transactional
    public VehicleResponse register(AppUserDetails user,
                                    VehicleRegisterCommand command) {
        Long householdId = requireHousehold(user);
        String plateNumber = PlateNumbers.normalize(command.plateNumber());
        if (!PlateNumbers.isValid(plateNumber)) {
            throw new BusinessException(ErrorCode.INVALID_PLATE_NUMBER,
                    "차량번호를 다시 확인해 주세요: " + command.plateNumber());
        }

        checkQuota(householdId);

        Optional<ResidentVehicle> occupied =
                repository.findByPlateNumberAndStatus(plateNumber, VehicleStatus.ACTIVE);
        if (occupied.isPresent()) {
            // 어느 세대가 쓰고 있는지는 알려 주지 않는다. 번호만 넣어 보면
            // 그 차가 몇 동 몇 호인지 알 수 있게 되기 때문이다.
            throw new BusinessException(ErrorCode.DUPLICATE_PLATE_NUMBER,
                    "이미 등록된 차량번호입니다. 관리사무소에 문의해 주세요.");
        }

        ResidentVehicle vehicle = repository
                .findByPlateNumberAndStatus(plateNumber, VehicleStatus.REMOVED)
                .filter(item -> item.getHouseholdId().equals(householdId))
                .map(item -> {
                    item.restore();
                    item.changeInfo(command.modelName(), command.color());
                    return item;
                })
                .orElseGet(() -> ResidentVehicle.register(householdId, user.userId(),
                        plateNumber, command.modelName(), command.color()));

        ResidentVehicle saved = persist(vehicle);
        auditService.record(AuditAction.VEHICLE_REGISTER, "VEHICLE", saved.getId(),
                user, null, plateNumber, command.modelName());
        return VehicleResponse.from(saved);
    }

    /** 차량 정보를 고친다. 번호는 바꿀 수 없다. */
    @Transactional
    public VehicleResponse changeInfo(AppUserDetails user, Long vehicleId,
                                      String modelName, String color) {
        ResidentVehicle vehicle = findOwned(user, vehicleId);
        vehicle.changeInfo(modelName, color);
        return VehicleResponse.from(repository.save(vehicle));
    }

    /** 차량 등록을 해제한다. 행은 남긴다. */
    @Transactional
    public VehicleResponse remove(AppUserDetails user, Long vehicleId) {
        ResidentVehicle vehicle = findOwned(user, vehicleId);
        vehicle.remove(OffsetDateTime.now());
        ResidentVehicle saved = repository.save(vehicle);
        auditService.record(AuditAction.VEHICLE_REMOVE, "VEHICLE", vehicleId, user,
                vehicle.getPlateNumber(), "REMOVED", null);
        return VehicleResponse.from(saved);
    }

    // ------------------------------------------------------------ 내부

    private Long requireHousehold(AppUserDetails user) {
        if (user.householdId() == null) {
            throw new BusinessException(ErrorCode.HOUSEHOLD_NOT_FOUND,
                    "세대가 지정되지 않은 계정입니다.");
        }
        return user.householdId();
    }

    /**
     * 차량을 꺼내면서 소유권을 함께 확인한다.
     *
     * <p>{@code findById} 로 꺼낸 뒤 세대를 확인하는 방식과, 처음부터
     * 세대 조건을 걸어 찾는 방식 중 뒤쪽을 택했다. 앞쪽은 깜빡하고
     * 확인을 빠뜨릴 수 있지만, 뒤쪽은 조건을 빠뜨리면 아예 못 찾는다.
     * 실수가 '못 찾음'으로 끝나는 설계가 안전하다.</p>
     */
    private ResidentVehicle findOwned(AppUserDetails user, Long vehicleId) {
        ResidentVehicle vehicle = repository.findById(vehicleId)
                .orElseThrow(() -> new BusinessException(ErrorCode.VEHICLE_NOT_FOUND));
        if (!user.isStaff() && !vehicle.getHouseholdId().equals(user.householdId())) {
            throw new BusinessException(ErrorCode.FORBIDDEN_HOUSEHOLD,
                    "다른 세대의 차량은 변경할 수 없습니다.");
        }
        return vehicle;
    }

    private void checkQuota(Long householdId) {
        int quota = householdRepository.findById(householdId)
                .map(household -> household.getParkingQuota())
                .orElseThrow(() -> new BusinessException(
                        ErrorCode.HOUSEHOLD_NOT_FOUND));
        long registered = repository.countByHouseholdIdAndStatus(
                householdId, VehicleStatus.ACTIVE);
        if (registered >= quota) {
            throw new BusinessException(ErrorCode.VEHICLE_LIMIT_EXCEEDED,
                    "세대당 " + quota + "대까지 등록할 수 있습니다.");
        }
    }

    /** DB 의 부분 유일 인덱스에 걸린 경우를 업무 예외로 바꾼다. */
    private ResidentVehicle persist(ResidentVehicle vehicle) {
        try {
            return repository.saveAndFlush(vehicle);
        } catch (DataIntegrityViolationException ex) {
            throw new BusinessException(ErrorCode.DUPLICATE_PLATE_NUMBER,
                    "이미 등록된 차량번호입니다.", ex);
        }
    }
}
