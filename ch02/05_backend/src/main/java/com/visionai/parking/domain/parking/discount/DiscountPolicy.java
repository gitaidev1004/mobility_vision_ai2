package com.visionai.parking.domain.parking.discount;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.visionai.parking.common.BaseTimeEntity;
import com.visionai.parking.domain.parking.fee.AppliedDiscount;
import com.visionai.parking.domain.parking.fee.DiscountKind;
import com.visionai.parking.domain.parking.lot.ParkingLot;

/**
 * 할인 정책. 방문 차량 무료 시간, 제휴 할인율, 쿠폰 금액을 한 테이블에 담는다.
 *
 * <p>세 가지를 한 테이블에 두면서도 섞이지 않게 하는 장치가 {@code kind} 다.
 * 계산기는 이 값으로 적용 시점을 가른다. 무료 시간은 금액 계산 전에 분을
 * 빼고, 정률과 정액은 총액이 나온 뒤에 적용한다.</p>
 */
@Entity
@Table(name = "discount_policy")
public class DiscountPolicy extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "discount_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lot_id", nullable = false)
    private ParkingLot lot;

    @Column(name = "discount_code", nullable = false, length = 20)
    private String discountCode;

    @Column(name = "discount_name", nullable = false, length = 60)
    private String discountName;

    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "kind", nullable = false, columnDefinition = "discount_kind")
    private DiscountKind kind;

    @Column(name = "value", nullable = false)
    private int value;

    @Column(name = "active", nullable = false)
    private boolean active = true;

    protected DiscountPolicy() {
    }

    public static DiscountPolicy of(ParkingLot lot, String code, String name,
                                    DiscountKind kind, int value) {
        if (kind == DiscountKind.RATE && (value < 0 || value > 100)) {
            throw new IllegalArgumentException("정률 할인은 0~100 사이여야 한다.");
        }
        DiscountPolicy policy = new DiscountPolicy();
        policy.lot = lot;
        policy.discountCode = code;
        policy.discountName = name;
        policy.kind = kind;
        policy.value = value;
        return policy;
    }

    /** 계산기에 넘길 순수 값 객체로 바꾼다. */
    public AppliedDiscount toApplied() {
        return new AppliedDiscount(discountCode, discountName, kind, value);
    }

    public void update(String name, int value, boolean active) {
        if (kind == DiscountKind.RATE && (value < 0 || value > 100)) {
            throw new IllegalArgumentException("정률 할인은 0~100 사이여야 한다.");
        }
        this.discountName = name;
        this.value = value;
        this.active = active;
    }

    public Long getId() {
        return id;
    }

    public String getDiscountCode() {
        return discountCode;
    }

    public String getDiscountName() {
        return discountName;
    }

    public DiscountKind getKind() {
        return kind;
    }

    public int getValue() {
        return value;
    }

    public boolean isActive() {
        return active;
    }
}
