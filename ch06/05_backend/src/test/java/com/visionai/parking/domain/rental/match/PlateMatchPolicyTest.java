package com.visionai.parking.domain.rental.match;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * 번호 비교 판정기 단위 테스트.
 *
 * <p>스프링 컨텍스트를 띄우지 않는다. 순수 자바 클래스이므로 수백 건을 돌려도
 * 1초가 걸리지 않는다. 자기 검증 하네스와 내용이 겹치지만, 하네스는 사람이
 * 눈으로 보는 용도이고 이 테스트는 빌드가 막는 용도다.</p>
 */
class PlateMatchPolicyTest {

    private final PlateMatchPolicy policy = new PlateMatchPolicy();

    @ParameterizedTest(name = "{0} ↔ {1} → {4}")
    @CsvSource({
            "34허1721, 34허1721, 0.92, 0.88, EXACT",
            "34허1721, '34허 1721', 0.92, 0.88, EXACT",
            "34허1721, 34허1727, 0.92, 0.88, LIKELY",
            "34허1721, 34허1721, 0.60, 0.88, LIKELY",
            "34허1721, 34하1721, 0.92, 0.88, MISMATCH",
            "34허1721, 61호3045, 0.92, 0.88, MISMATCH",
            "34허1721, '', 0.92, 0.88, UNREADABLE",
            "34허1721, 34허1721, 0.20, 0.88, UNREADABLE",
    })
    @DisplayName("경계값마다 정해진 판정이 나온다")
    void judges(String reserved, String read, double detect, double ocr,
                MatchVerdict expected) {
        assertThat(policy.judge(reserved, read, detect, ocr).verdict())
                .isEqualTo(expected);
    }

    @Test
    @DisplayName("용도 문자는 어떤 경우에도 치환 후보가 아니다")
    void hangulIsNeverSubstituted() {
        PlateMatchResult result = policy.judge("34허1721", "34하1721", 0.99, 0.99);
        assertThat(result.verdict()).isEqualTo(MatchVerdict.MISMATCH);
        assertThat(result.diffs()).singleElement()
                .extracting(PlateDiff::kind)
                .isEqualTo(PlateDiff.DiffKind.HANGUL);
    }

    @Test
    @DisplayName("한 글자 차이는 자동 통과도 차단도 아닌 확인 요청이다")
    void oneDigitGoesToReview() {
        PlateMatchResult result = policy.judge("34허1721", "34허1727", 0.95, 0.95);
        assertThat(result.verdict()).isEqualTo(MatchVerdict.LIKELY);
        assertThat(result.autoProceed()).isFalse();
        assertThat(result.needsReview()).isTrue();
        assertThat(result.diffSummary()).contains("7번째 글자");
    }

    @Test
    @DisplayName("확인 요청 화면에 쓸 차이 설명이 들어 있다")
    void diffIsExplained() {
        PlateMatchResult result = policy.judge("34허1721", "34허1727", 0.95, 0.95);
        assertThat(result.diffs()).hasSize(1);
        assertThat(result.editDistance()).isEqualTo(1);
    }
}
