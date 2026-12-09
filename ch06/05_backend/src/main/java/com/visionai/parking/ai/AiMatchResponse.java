package com.visionai.parking.ai;

import java.util.List;

/**
 * AI 서버의 번호 비교 응답.
 *
 * <p>AI 서버가 이미 판정을 내려 주지만 업무 서버는 그 값을 그대로 믿지 않는다.
 * 같은 규칙을 자바로도 한 번 더 돌려 두 판정이 같은지 확인한다. 판정이 갈리면
 * 그 자체를 사고로 보고 확인 요청으로 보낸다.</p>
 *
 * @param verdict          EXACT / LIKELY / MISMATCH / UNREADABLE
 * @param recognizedPlate  정규화된 인식 번호
 * @param rawText          OCR 원본 문자열
 * @param editDistance     편집 거리
 * @param detectConfidence 탐지 신뢰도
 * @param ocrConfidence    인식 신뢰도
 * @param reason           판정 사유
 * @param diffs            자리별 차이 설명
 */
public record AiMatchResponse(String verdict, String recognizedPlate, String rawText,
                              int editDistance, double detectConfidence,
                              double ocrConfidence, String reason, List<String> diffs) {
}
