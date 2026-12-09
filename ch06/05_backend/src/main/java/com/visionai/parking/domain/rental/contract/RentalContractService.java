package com.visionai.parking.domain.rental.contract;

import java.time.OffsetDateTime;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.visionai.parking.common.BusinessException;
import com.visionai.parking.domain.rental.RentalErrorCode;
import com.visionai.parking.domain.rental.RentalRuleException;
import com.visionai.parking.domain.rental.contract.dto.ContractResponse;
import com.visionai.parking.domain.rental.contract.dto.ReservationRequest;
import com.visionai.parking.domain.rental.customer.Customer;
import com.visionai.parking.domain.rental.customer.CustomerService;
import com.visionai.parking.domain.rental.vehicle.RentalVehicle;
import com.visionai.parking.domain.rental.vehicle.RentalVehicleService;
import com.visionai.parking.domain.rental.vehicle.VehicleStatus;

/**
 * 예약·계약 서비스.
 *
 * <p>순수 자바 쪽에서 올라온 {@link RentalRuleException} 을 업무 오류 코드로
 * 번역하는 자리이기도 하다. 상태 기계와 시각 규칙은 스프링을 모르는 채로 두고,
 * 바깥 껍데기만 여기서 씌운다.</p>
 */
@Service
@Transactional(readOnly = true)
public class RentalContractService {

    private final RentalContractRepository repository;
    private final RentalVehicleService vehicleService;
    private final CustomerService customerService;

    public RentalContractService(RentalContractRepository repository,
                                 RentalVehicleService vehicleService,
                                 CustomerService customerService) {
        this.repository = repository;
        this.vehicleService = vehicleService;
        this.customerService = customerService;
    }

    @Transactional
    public ContractResponse reserve(ReservationRequest request) {
        RentalVehicle vehicle = vehicleService.getById(request.vehicleId());
        Customer customer = customerService.getById(request.customerId());

        if (!customer.licenseValidOn(request.rentFrom().toLocalDate())) {
            throw new BusinessException(RentalErrorCode.RESERVATION_PERIOD_INVALID,
                    "대여 시작일에 운전면허가 만료된다.");
        }
        List<RentalContract> overlapped = repository.findOverlapping(
                vehicle.getId(), request.rentFrom(), request.rentTo());
        if (!overlapped.isEmpty()) {
            throw new BusinessException(RentalErrorCode.RESERVATION_OVERLAPPED,
                    "기간이 겹치는 계약이 있다: " + overlapped.get(0).getContractNo());
        }

        RentalContract contract = translate(() -> new RentalContract(
                nextContractNo(), vehicle, customer, request.rentFrom(), request.rentTo()));
        vehicle.changeStatus(VehicleStatus.RESERVED);
        return ContractResponse.of(repository.save(contract));
    }

    /** 계약 번호를 연도와 일련번호로 만든다. 사람이 전화로 불러 줄 수 있어야 한다. */
    private String nextContractNo() {
        int year = OffsetDateTime.now().getYear();
        long serial = repository.count() + 1;
        return String.format("RC-%d-%04d", year, serial);
    }

    public RentalContract getByNo(String contractNo) {
        return repository.findByContractNo(contractNo)
                .orElseThrow(() -> new BusinessException(RentalErrorCode.CONTRACT_NOT_FOUND,
                        "계약을 찾을 수 없다: " + contractNo));
    }

    public List<ContractResponse> findByStatus(ContractStatus status) {
        return repository.findByStatusOrderByRentFromAsc(status).stream()
                .map(ContractResponse::of).toList();
    }

    public List<ContractResponse> findOverdue() {
        return repository.findOverdue(OffsetDateTime.now()).stream()
                .map(ContractResponse::of).toList();
    }

    public ContractResponse detail(String contractNo) {
        return ContractResponse.of(getByNo(contractNo));
    }

    @Transactional
    public ContractResponse cancel(String contractNo, String reason) {
        RentalContract contract = getByNo(contractNo);
        translate(() -> {
            contract.cancel(reason);
            return null;
        });
        contract.getVehicle().changeStatus(VehicleStatus.AVAILABLE);
        return ContractResponse.of(contract);
    }

    @Transactional
    public ContractResponse close(String contractNo) {
        RentalContract contract = getByNo(contractNo);
        translate(() -> {
            contract.close(OffsetDateTime.now());
            return null;
        });
        contract.getVehicle().changeStatus(VehicleStatus.AVAILABLE);
        return ContractResponse.of(contract);
    }

    /**
     * 순수 자바 예외를 업무 예외로 바꾼다.
     *
     * <p>이 한 겹 덕분에 상태 기계는 스프링을 전혀 모른 채로 JDK 만으로
     * 시험할 수 있고, 화면은 여전히 친절한 한글 메시지를 받는다.</p>
     */
    public static <T> T translate(java.util.function.Supplier<T> action) {
        try {
            return action.get();
        } catch (RentalRuleException error) {
            RentalErrorCode code = toErrorCode(error.code());
            throw new BusinessException(code, error.getMessage());
        }
    }

    private static RentalErrorCode toErrorCode(String name) {
        try {
            return RentalErrorCode.valueOf(name);
        } catch (IllegalArgumentException ignored) {
            return RentalErrorCode.CONTRACT_STATE_INVALID;
        }
    }
}
