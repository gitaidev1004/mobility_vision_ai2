package com.visionai.parking.domain.rental.match;

import java.util.List;

/**
 * 번호 비교 판정 결과. 화면·확인 요청·감사 로그가 모두 이 값을 쓴다.
 *
 * @param verdict          네 가지 판정
 * @param reservedPlate    예약에 적힌 차량번호(정규화 결과)
 * @param recognizedPlate  인식된 차량번호(정규화 결과)
 * @param rawText          OCR 원본 문자열. 정규화가 무엇을 바꿨는지 추적하려면 꼭 남긴다.
 * @param editDistance     두 번호의 편집 거리
 * @param diffs            자리별 차이 목록
 * @param detectConfidence 번호판 탐지 신뢰도
 * @param ocrConfidence    문자 인식 신뢰도
 * @param reason           판정 사유(한 줄)
 */
public record PlateMatchResult(
        MatchVerdict verdict,
        String reservedPlate,
        String recognizedPlate,
        String rawText,
        int editDistance,
        List<PlateDiff> diffs,
        double detectConfidence,
        double ocrConfidence,
        String reason) {

    public PlateMatchResult {
        diffs = diffs == null ? List.of() : List.copyOf(diffs);
    }

    /** 자동 진행 가능 여부 */
    public boolean autoProceed() {
        return verdict.autoProceed();
    }

    /** 확인 요청을 만들어야 하는지 */
    public boolean needsReview() {
        return verdict.needsReview();
    }

    /** 차이를 한 줄로 이어 붙인다. 확인 요청 화면의 안내 문구가 된다. */
    public String diffSummary() {
        if (diffs.isEmpty()) {
            return "차이 없음";
        }
        StringBuilder builder = new StringBuilder();
        for (PlateDiff diff : diffs) {
            if (!builder.isEmpty()) {
                builder.append(", ");
            }
            builder.append(diff.describe());
        }
        return builder.toString();
    }

    /** 자기 검증 하네스와 교차 검증에 쓰는 한 줄 표기 */
    public String toLine() {
        return String.format("%-10s dist=%d %s", verdict, editDistance, reason);
    }
}
