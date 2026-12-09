package com.visionai.parking.domain.visit;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import com.visionai.parking.domain.visit.policy.VisitWindowPolicy;
import com.visionai.parking.domain.visit.policy.VisitWindowRules;
import com.visionai.parking.domain.visit.policy.WindowVerdict;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * 허용 시간 판정 단위 시험.
 *
 * <p>tools/VisitWindowSelfCheck 와 같은 경계값을 쓴다. 하네스는 규칙을
 * 고칠 때 바로 돌려 보는 용도이고, 이 시험은 빌드 파이프라인이 막아 주는
 * 용도다. 둘 다 두는 이유는 하네스를 돌리는 것을 잊어도 빌드가 깨지도록
 * 하기 위해서다.</p>
 */
class VisitWindowPolicyTest {

    private static final ZoneOffset KST = ZoneOffset.ofHours(9);
    private static final OffsetDateTime FROM =
            OffsetDateTime.of(2026, 3, 12, 14, 0, 0, 0, KST);
    private static final OffsetDateTime TO =
            OffsetDateTime.of(2026, 3, 12, 18, 0, 0, 0, KST);

    private final VisitWindowPolicy policy =
            new VisitWindowPolicy(VisitWindowRules.DEFAULT);

    @ParameterizedTest(name = "{0} 입차 -> {1}")
    @CsvSource({
            "13:29:59, OUT_OF_WINDOW",
            "13:30:00, EARLY",
            "13:59:59, EARLY",
            "14:00:00, ON_TIME",
            "18:00:00, ON_TIME",
            "18:00:01, LATE",
            "18:30:00, LATE",
            "18:30:01, OUT_OF_WINDOW",
    })
    @DisplayName("유예 경계에서 판정이 바뀐다")
    void judgeEntryBoundaries(String time, WindowVerdict expected) {
        String[] parts = time.split(":");
        OffsetDateTime entered = OffsetDateTime.of(2026, 3, 12,
                Integer.parseInt(parts[0]), Integer.parseInt(parts[1]),
                Integer.parseInt(parts[2]), 0, KST);
        assertThat(policy.judgeEntry(FROM, TO, entered).verdict()).isEqualTo(expected);
    }

    @Test
    @DisplayName("유예가 0분인 단지에서는 1초만 늦어도 벗어난다")
    void zeroGrace() {
        VisitWindowPolicy strict =
                new VisitWindowPolicy(VisitWindowRules.DEFAULT.withGrace(0));
        assertThat(strict.judgeEntry(FROM, TO, TO.plusSeconds(1)).verdict())
                .isEqualTo(WindowVerdict.OUT_OF_WINDOW);
    }

    @Test
    @DisplayName("체류가 상한을 넘으면 OVERSTAY 다")
    void overstay() {
        assertThat(policy.judgeExit(TO, FROM.minusMinutes(30),
                FROM.plusHours(6)).verdict()).isEqualTo(WindowVerdict.OVERSTAY);
    }

    @Test
    @DisplayName("종료가 시작보다 앞서면 예약 구간을 거절한다")
    void rejectInvertedWindow() {
        assertThat(policy.validateWindow(TO, FROM, FROM.minusHours(4)))
                .contains("시작 시각보다 뒤여야");
    }

    @Test
    @DisplayName("구간이 12시간을 넘으면 거절한다")
    void rejectTooLongWindow() {
        assertThat(policy.validateWindow(FROM, FROM.plusHours(13),
                FROM.minusHours(1))).contains("12시간을 넘을 수 없다");
    }
}
