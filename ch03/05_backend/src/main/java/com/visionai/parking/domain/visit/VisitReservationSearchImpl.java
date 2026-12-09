package com.visionai.parking.domain.visit;

import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.TypedQuery;

/**
 * 조건이 있는 것만 WHERE 절에 붙이는 검색 구현.
 *
 * <p>문자열을 이어 붙여 질의를 만들지만, 사용자가 넣은 값은 절대 문자열에
 * 넣지 않는다. 값은 전부 이름 붙인 파라미터로 넘긴다. 이 구분이 SQL
 * 주입을 막는 선이다. 특히 {@code plateNumber} 는 검색창에서 그대로 오는
 * 값이라 한 번이라도 문자열에 섞으면 바로 구멍이 된다.</p>
 *
 * <p>세대 조건은 {@link VisitAccessPolicy} 가 미리 덮어쓴 값만 들어온다.
 * 이 클래스는 조건 객체를 믿고 쓰므로, 정책을 거치지 않은 조건을 넘기면
 * 그대로 전체 조회가 된다. 그래서 서비스 계층에서만 부르도록 한다.</p>
 */
public class VisitReservationSearchImpl implements VisitReservationSearch {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public List<VisitReservation> search(VisitSearchCondition condition) {
        List<String> clauses = buildClauses(condition);
        String jpql = "select v from VisitReservation v"
                + where(clauses) + " order by v.visitFrom desc";
        TypedQuery<VisitReservation> query =
                entityManager.createQuery(jpql, VisitReservation.class);
        bind(query, condition);
        return query.setMaxResults(500).getResultList();
    }

    @Override
    public long countBy(VisitSearchCondition condition) {
        List<String> clauses = buildClauses(condition);
        TypedQuery<Long> query = entityManager.createQuery(
                "select count(v) from VisitReservation v" + where(clauses), Long.class);
        bind(query, condition);
        return query.getSingleResult();
    }

    private List<String> buildClauses(VisitSearchCondition condition) {
        List<String> clauses = new ArrayList<>();
        if (condition.householdId() != null) {
            clauses.add("v.householdId = :householdId");
        }
        if (condition.plateNumber() != null && !condition.plateNumber().isBlank()) {
            clauses.add("v.plateNumber like :plateNumber");
        }
        if (condition.status() != null) {
            clauses.add("v.status = :status");
        }
        if (condition.from() != null) {
            clauses.add("v.visitFrom >= :from");
        }
        if (condition.to() != null) {
            clauses.add("v.visitFrom < :to");
        }
        return clauses;
    }

    private String where(List<String> clauses) {
        return clauses.isEmpty() ? "" : " where " + String.join(" and ", clauses);
    }

    private void bind(TypedQuery<?> query, VisitSearchCondition condition) {
        if (condition.householdId() != null) {
            query.setParameter("householdId", condition.householdId());
        }
        if (condition.plateNumber() != null && !condition.plateNumber().isBlank()) {
            query.setParameter("plateNumber", "%" + condition.plateNumber().trim() + "%");
        }
        if (condition.status() != null) {
            query.setParameter("status", condition.status());
        }
        if (condition.from() != null) {
            query.setParameter("from", condition.from());
        }
        if (condition.to() != null) {
            query.setParameter("to", condition.to());
        }
    }
}
