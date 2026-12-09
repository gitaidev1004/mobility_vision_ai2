package com.visionai.parking.domain.rental.match;

/**
 * 번호 비교에 쓰는 신뢰도 임계값.
 *
 * <p>1장의 {@code confidence_policy.py} 와 같은 네 값을 쓴다. 렌터카는
 * 인수 현장이 실내 주차장인 경우가 많아 조명이 고르고, 차량이 멈춘 상태에서
 * 촬영하므로 주차장 입구보다 조건이 좋다. 그래서 자동 처리 기준을 주차장보다
 * 조금 높게 잡아도 통과율이 떨어지지 않는다.</p>
 *
 * @param detectAuto 자동 진행에 필요한 탐지 신뢰도
 * @param detectMin  이 값 미만이면 탐지 실패로 본다
 * @param ocrAuto    자동 진행에 필요한 인식 신뢰도
 * @param ocrMin     이 값 미만이면 판독 불가로 본다
 */
public record MatchThresholds(double detectAuto, double detectMin,
                              double ocrAuto, double ocrMin) {

    /** 렌터카 인수·반납 기본값 */
    public static final MatchThresholds DEFAULT =
            new MatchThresholds(0.70, 0.35, 0.80, 0.45);

    public MatchThresholds {
        if (detectAuto < detectMin || ocrAuto < ocrMin) {
            throw new IllegalArgumentException("자동 기준이 최소 기준보다 낮다");
        }
    }

    /** 탐지 신뢰도가 판독 가능 범위 안인가. */
    public boolean detectUsable(double confidence) {
        return confidence >= detectMin;
    }

    /** 인식 신뢰도가 판독 가능 범위 안인가. */
    public boolean ocrUsable(double confidence) {
        return confidence >= ocrMin;
    }

    /** 두 신뢰도가 모두 자동 처리 기준을 넘는가. */
    public boolean autoReady(double detectConfidence, double ocrConfidence) {
        return detectConfidence >= detectAuto && ocrConfidence >= ocrAuto;
    }
}
