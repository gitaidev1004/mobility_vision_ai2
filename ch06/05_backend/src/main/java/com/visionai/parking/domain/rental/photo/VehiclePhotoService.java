package com.visionai.parking.domain.rental.photo;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.visionai.parking.common.BusinessException;
import com.visionai.parking.domain.rental.RentalErrorCode;
import com.visionai.parking.domain.rental.contract.RentalContract;
import com.visionai.parking.domain.rental.contract.RentalContractService;
import com.visionai.parking.domain.rental.handover.HandoverType;
import com.visionai.parking.domain.rental.inspection.InspectionItem;
import com.visionai.parking.domain.rental.photo.dto.PhotoRegisterRequest;
import com.visionai.parking.domain.rental.photo.dto.PhotoResponse;

/**
 * 차량 사진 서비스.
 *
 * <p>열람 권한은 경로 앞부분만 보고 판단한다. 사진 한 장마다 권한을 들고 있으면
 * 계약 하나에 수십 건의 권한 행이 생기고, 계약이 끝났을 때 일괄 회수하기도
 * 어렵다. "이 계약을 볼 수 있으면 이 계약의 사진을 볼 수 있다"로 단순하게 둔다.</p>
 */
@Service
@Transactional(readOnly = true)
public class VehiclePhotoService {

    private final VehiclePhotoRepository repository;
    private final RentalContractService contractService;

    public VehiclePhotoService(VehiclePhotoRepository repository,
                               RentalContractService contractService) {
        this.repository = repository;
        this.contractService = contractService;
    }

    /** 업로드 전에 저장 경로를 발급한다. 클라이언트는 이 경로로만 올릴 수 있다. */
    public String issuePath(String contractNo, HandoverType type, InspectionItem item) {
        contractService.getByNo(contractNo);
        return RentalContractService.translate(() ->
                PhotoPathRule.build(contractNo, type, item, UUID.randomUUID()));
    }

    @Transactional
    public PhotoResponse register(String contractNo, PhotoRegisterRequest request) {
        RentalContract contract = contractService.getByNo(contractNo);
        VehiclePhoto photo = RentalContractService.translate(() ->
                new VehiclePhoto(contract, request.handoverType(), request.item(),
                        request.storagePath(), request.byteSize(),
                        request.takenAtOrNow(), request.uploadedBy()));
        return PhotoResponse.of(repository.save(photo));
    }

    public List<PhotoResponse> findAll(String contractNo) {
        RentalContract contract = contractService.getByNo(contractNo);
        return repository.findByContractIdOrderByTakenAtAsc(contract.getId())
                .stream().map(PhotoResponse::of).toList();
    }

    /**
     * 인수 사진과 반납 사진을 항목별로 짝지어 돌려준다.
     *
     * <p>비교 화면은 "같은 항목의 두 장"을 나란히 보여 줘야 한다. 경로 규칙에
     * 항목이 들어 있으므로 짝짓기가 질의 한 번으로 끝난다.</p>
     */
    public Map<InspectionItem, Map<String, List<PhotoResponse>>> pairs(String contractNo) {
        RentalContract contract = contractService.getByNo(contractNo);
        return repository.findByContractIdOrderByTakenAtAsc(contract.getId()).stream()
                .collect(Collectors.groupingBy(VehiclePhoto::getInspectionItem,
                        Collectors.groupingBy(photo -> photo.getHandoverType().name(),
                                Collectors.mapping(PhotoResponse::of,
                                        Collectors.toList()))));
    }

    /** 열람 권한 검사. 경로의 계약 번호와 요청한 계약이 같아야 한다. */
    public void checkAccess(String contractNo, String storagePath) {
        String owner = RentalContractService.translate(() ->
                PhotoPathRule.contractNoOf(storagePath));
        if (!owner.equals(contractNo)) {
            throw new BusinessException(RentalErrorCode.PHOTO_ACCESS_DENIED,
                    "다른 계약의 사진은 열람할 수 없다.");
        }
    }

    public long countOf(String contractNo, HandoverType type) {
        RentalContract contract = contractService.getByNo(contractNo);
        return repository.countByContractIdAndHandoverType(contract.getId(), type);
    }
}
