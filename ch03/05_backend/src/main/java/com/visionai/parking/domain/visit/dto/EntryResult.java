package com.visionai.parking.domain.visit.dto;

import java.util.List;

import com.visionai.parking.ai.AiVerifyResponse;
import com.visionai.parking.domain.visit.policy.WindowVerdict;

/**
 * 입차 판정 결과.
 *
 * <p>{@code allowed} 하나만 돌려주면 출입구 단말은 차단기를 열지 말지만
 * 알 수 있고, 경비실 화면은 왜 막혔는지 보여 줄 수 없다. 판정 근거와
 * 인식 신뢰도를 함께 실어 두 쪽이 같은 응답을 쓰게 한다.</p>
 *
 * @param allowed       차단기를 자동으로 열어도 되는가
 * @param visitClass    AI 가 내린 구분
 * @param plateNumber   확정된 차량번호
 * @param visitId       짝지어진 예약 번호(없으면 null)
 * @param verdict       허용 시간 판정
 * @param reason        사람이 읽을 근거
 * @param candidates    유사 후보 번호
 * @param detectConfidence 탐지 신뢰도
 * @param ocrConfidence 인식 신뢰도
 */
public record EntryResult(
        boolean allowed, String visitClass, String plateNumber, Long visitId,
        WindowVerdict verdict, String reason, List<String> candidates,
        double detectConfidence, double ocrConfidence) {

    public static EntryResult pass(AiVerifyResponse ai, String reason,
                                   Long visitId, WindowVerdict verdict) {
        return new EntryResult(true, ai.visitClass(), ai.plateNumber(), visitId,
                verdict, reason, ai.candidates(), ai.detectConfidence(),
                ai.ocrConfidence());
    }

    public static EntryResult hold(AiVerifyResponse ai, String reason) {
        return hold(ai, reason, null, null);
    }

    public static EntryResult hold(AiVerifyResponse ai, String reason,
                                   Long visitId, WindowVerdict verdict) {
        return new EntryResult(false, ai.visitClass(), ai.plateNumber(), visitId,
                verdict, reason, ai.candidates(), ai.detectConfidence(),
                ai.ocrConfidence());
    }
}
