package com.visionai.parking.domain.parking.fee;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import com.visionai.parking.common.BaseTimeEntity;
import com.visionai.parking.domain.parking.lot.ParkingLot;

/**
 * 요금 정책 테이블과 매핑되는 엔티티.
 *
 * <p>계산에 쓰는 {@link FeePolicy} 와 굳이 나눈 이유가 여기 있다. 이 클래스는
 * JPA 애너테이션과 영속성 컨텍스트에 묶여 있어 단독으로 만들기 번거롭다.
 * 계산기가 이 타입을 직접 받게 하면, 요금 규칙 하나를 시험하려고 스프링
 * 컨텍스트와 데이터베이스를 함께 띄워야 한다.</p>
 *
 * <p>{@link #toPolicy()} 가 둘 사이의 유일한 다리다. 이 메서드만 통과하면
 * 그 뒤의 계산은 완전히 순수한 자바다.</p>
 */
@Entity
@Table(name = "fee_policy")
public class FeePolicyEntity extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "policy_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lot_id", nullable = false)
    private ParkingLot lot;

    @Column(name = "policy_name", nullable = false, length = 60)
    private String policyName;

    @Column(name = "base_minutes", nullable = false)
    private int baseMinutes;

    @Column(name = "base_fee", nullable = false)
    private int baseFee;

    @Column(name = "unit_minutes", nullable = false)
    private int unitMinutes;

    @Column(name = "unit_fee", nullable = false)
    private int unitFee;

    @Column(name = "daily_cap", nullable = false)
    private int dailyCap;

    @Column(name = "free_minutes", nullable = false)
    private int freeMinutes;

    @Column(name = "active", nullable = false)
    private boolean active = true;

    protected FeePolicyEntity() {
    }

    public static FeePolicyEntity of(ParkingLot lot, String policyName,
                                     FeePolicy policy) {
        FeePolicyEntity entity = new FeePolicyEntity();
        entity.lot = lot;
        entity.policyName = policyName;
        entity.apply(policy);
        return entity;
    }

    /** 계산기가 쓰는 순수 값 객체로 바꾼다. */
    public FeePolicy toPolicy() {
        return new FeePolicy(baseMinutes, baseFee, unitMinutes, unitFee,
                dailyCap, freeMinutes);
    }

    /** 정책 값을 통째로 바꾼다. 항목을 하나씩 바꾸면 중간 상태가 생긴다. */
    public void apply(FeePolicy policy) {
        this.baseMinutes = policy.baseMinutes();
        this.baseFee = policy.baseFee();
        this.unitMinutes = policy.unitMinutes();
        this.unitFee = policy.unitFee();
        this.dailyCap = policy.dailyCap();
        this.freeMinutes = policy.freeMinutes();
    }

    public void rename(String policyName) {
        this.policyName = policyName;
    }

    /** 이 정책을 내린다. 활성 정책이 하나뿐이라는 제약을 피해 가는 통로다. */
    public void deactivate() {
        this.active = false;
    }

    public void activate() {
        this.active = true;
    }

    public Long getId() {
        return id;
    }

    public ParkingLot getLot() {
        return lot;
    }

    public String getPolicyName() {
        return policyName;
    }

    public boolean isActive() {
        return active;
    }

    public int getBaseMinutes() {
        return baseMinutes;
    }

    public int getBaseFee() {
        return baseFee;
    }

    public int getUnitMinutes() {
        return unitMinutes;
    }

    public int getUnitFee() {
        return unitFee;
    }

    public int getDailyCap() {
        return dailyCap;
    }

    public int getFreeMinutes() {
        return freeMinutes;
    }
}
