package com.visionai.parking.domain.rental.contract;

import java.time.OffsetDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import com.visionai.parking.common.BaseTimeEntity;
import com.visionai.parking.domain.rental.customer.Customer;
import com.visionai.parking.domain.rental.vehicle.RentalVehicle;

/**
 * 렌터카 계약.
 *
 * <p>예약과 계약을 따로 두지 않았다. 예약이 확정되어 계약이 되는 것이 아니라,
 * 계약이 '예약' 상태로 시작한다고 본다. 두 테이블로 나누면 "예약은 취소됐는데
 * 계약은 살아 있는" 상태가 만들어질 수 있고, 그 상태를 막는 제약을 두 테이블에
 * 걸쳐 걸어야 한다. 한 테이블이면 상태 값 하나로 끝난다.</p>
 *
 * <p>상태 전이는 엔티티가 스스로 검사한다. 서비스가 상태를 직접 대입하지 못하도록
 * setter 를 두지 않았다. 중복 인수·중복 반납이 거부되는 자리가 여기다.</p>
 */
@Entity
@Table(name = "rental_contract")
public class RentalContract extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 사람이 부르는 계약 번호(RC-2026-0001). 화면과 확인서에 쓴다. */
    @Column(name = "contract_no", nullable = false, length = 20, unique = true)
    private String contractNo;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "vehicle_id", nullable = false)
    private RentalVehicle vehicle;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false)
    private Customer customer;

    /** 예약 당시의 차량번호 문자열. 차량 정보가 바뀌어도 계약은 그대로 남아야 한다. */
    @Column(name = "reserved_plate", nullable = false, length = 16)
    private String reservedPlate;

    @Column(name = "rent_from", nullable = false)
    private OffsetDateTime rentFrom;

    @Column(name = "rent_to", nullable = false)
    private OffsetDateTime rentTo;

    @Column(name = "picked_up_at")
    private OffsetDateTime pickedUpAt;

    @Column(name = "returned_at")
    private OffsetDateTime returnedAt;

    @Column(name = "closed_at")
    private OffsetDateTime closedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ContractStatus status = ContractStatus.RESERVED;

    @Column(name = "note", length = 300)
    private String note;

    protected RentalContract() {
    }

    public RentalContract(String contractNo, RentalVehicle vehicle, Customer customer,
                          OffsetDateTime rentFrom, OffsetDateTime rentTo) {
        // 생성 시점에 기간 규칙을 검사한다. 잘못된 기간은 저장조차 되지 않는다.
        new ContractTimeline(rentFrom, rentTo, null, null);
        this.contractNo = contractNo;
        this.vehicle = vehicle;
        this.customer = customer;
        this.reservedPlate = vehicle.getPlateNumber();
        this.rentFrom = rentFrom;
        this.rentTo = rentTo;
    }

    /** 현재 상태의 시각들을 값 객체로 묶어 돌려준다. */
    public ContractTimeline timeline() {
        return new ContractTimeline(rentFrom, rentTo, pickedUpAt, returnedAt);
    }

    /**
     * 차량 인수. 상태와 시각 규칙을 모두 통과해야 한다.
     *
     * @param at 실제 인수 시각
     */
    public void pickUp(OffsetDateTime at) {
        ContractTimeline next = timeline().withPickedUpAt(at);
        this.status = this.status.pickUp();
        this.pickedUpAt = next.pickedUpAt();
    }

    /**
     * 차량 반납.
     *
     * @param at 실제 반납 시각
     */
    public void giveBack(OffsetDateTime at) {
        ContractTimeline next = timeline().withReturnedAt(at);
        this.status = this.status.giveBack();
        this.returnedAt = next.returnedAt();
    }

    /** 계약 종료. 점검 확인과 정산이 끝난 뒤에 부른다. */
    public void close(OffsetDateTime at) {
        this.status = this.status.close();
        this.closedAt = at;
    }

    /** 예약 취소. 인수 전에만 가능하다. */
    public void cancel(String reason) {
        this.status = this.status.cancel();
        this.note = reason;
    }

    public void appendNote(String text) {
        this.note = (note == null || note.isBlank()) ? text : note + " / " + text;
    }

    public boolean overdue(OffsetDateTime now) {
        return status.vehicleOut() && now.isAfter(rentTo);
    }

    public Long getId() {
        return id;
    }

    public String getContractNo() {
        return contractNo;
    }

    public RentalVehicle getVehicle() {
        return vehicle;
    }

    public Customer getCustomer() {
        return customer;
    }

    public String getReservedPlate() {
        return reservedPlate;
    }

    public OffsetDateTime getRentFrom() {
        return rentFrom;
    }

    public OffsetDateTime getRentTo() {
        return rentTo;
    }

    public OffsetDateTime getPickedUpAt() {
        return pickedUpAt;
    }

    public OffsetDateTime getReturnedAt() {
        return returnedAt;
    }

    public OffsetDateTime getClosedAt() {
        return closedAt;
    }

    public ContractStatus getStatus() {
        return status;
    }

    public String getNote() {
        return note;
    }
}
