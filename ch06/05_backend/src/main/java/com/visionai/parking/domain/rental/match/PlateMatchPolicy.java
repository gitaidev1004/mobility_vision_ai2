package com.visionai.parking.domain.rental.match;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import com.visionai.parking.domain.vehicle.PlateNumbers;

/**
 * 예약 차량번호와 실제 인식된 차량번호를 비교해 네 가지 판정을 내리는 순수 계산기.
 *
 * <p>스프링도 JPA 도 쓰지 않는다. 입력은 문자열 둘과 신뢰도 둘뿐이고 출력은
 * {@link PlateMatchResult} 하나다. 이렇게 떼어 두면 JDK 만으로 경계값 수백 건을
 * 몇 초에 돌릴 수 있고, 같은 규칙을 파이썬으로 다시 쓴 뒤 두 구현이 같은 답을
 * 내는지 교차 검증할 수 있다.</p>
 *
 * <p>설계의 핵심은 "다르다"와 "잘못 읽었다"를 섞지 않는 것이다. 예약이
 * 12가3456 인데 카메라가 12가3455 로 읽었을 때, 차를 바꿔 내준 것인지 OCR 이
 * 한 글자 틀린 것인지는 이 함수가 알 수 없다. 알 수 없는 것을 아는 척하면
 * 안 되므로, 그 경우는 자동으로 통과시키지도 막지도 않고
 * {@link MatchVerdict#LIKELY} 로 보내 사람에게 넘긴다.</p>
 */
public final class PlateMatchPolicy {

    /** 비교 전에 떼어 낼 기호 */
    private static final Pattern NOISE = Pattern.compile("[\\s\\-_.·,:;'\"()\\[\\]/\\\\]");

    /** 구형 번호판의 지역명. 비교에서는 지역명을 뗀 핵심 번호만 본다. */
    private static final List<String> REGIONS = List.of(
            "서울", "부산", "대구", "인천", "광주", "대전", "울산", "세종",
            "경기", "강원", "충북", "충남", "전북", "전남", "경북", "경남", "제주");

    private final MatchThresholds thresholds;

    public PlateMatchPolicy() {
        this(MatchThresholds.DEFAULT);
    }

    public PlateMatchPolicy(MatchThresholds thresholds) {
        this.thresholds = thresholds == null ? MatchThresholds.DEFAULT : thresholds;
    }

    /**
     * 네 가지 판정 중 하나를 돌려준다.
     *
     * @param reservedPlate    예약·계약에 적힌 차량번호
     * @param rawText          OCR 이 돌려준 원본 문자열
     * @param detectConfidence 번호판 탐지 신뢰도(0.0~1.0)
     * @param ocrConfidence    문자 인식 신뢰도(0.0~1.0)
     */
    public PlateMatchResult judge(String reservedPlate, String rawText,
                                  double detectConfidence, double ocrConfidence) {
        String reserved = PlateNumbers.core(reservedPlate);
        String recognized = PlateNumbers.core(rawText);

        // ① 읽지 못한 경우를 가장 먼저 걸러 낸다. 비교 자체가 성립하지 않는다.
        String unreadable = unreadableReason(recognized, detectConfidence, ocrConfidence);
        if (unreadable != null) {
            return new PlateMatchResult(MatchVerdict.UNREADABLE, reserved, recognized,
                    text(rawText), -1, List.of(), detectConfidence, ocrConfidence, unreadable);
        }

        // ② 정규화 결과가 같으면 같은 차다. 남은 문제는 신뢰도뿐이다.
        if (reserved.equals(recognized)) {
            boolean ready = thresholds.autoReady(detectConfidence, ocrConfidence);
            return new PlateMatchResult(
                    ready ? MatchVerdict.EXACT : MatchVerdict.LIKELY,
                    reserved, recognized, text(rawText), 0, List.of(),
                    detectConfidence, ocrConfidence,
                    ready ? "번호 일치, 신뢰도 자동 처리 기준 충족"
                          : String.format("번호는 일치하나 신뢰도 미달(탐지 %.2f, 인식 %.2f)",
                                          detectConfidence, ocrConfidence));
        }

        // ③ 다르다면 어떻게 다른지를 본다. 비교용 형태는 영문을 숫자로 접지 않는다.
        String left = compareForm(reservedPlate);
        String right = compareForm(rawText);
        int distance = editDistance(left, right);

        if (left.length() != right.length()) {
            return mismatch(reserved, recognized, rawText, distance, List.of(),
                    detectConfidence, ocrConfidence,
                    String.format("글자 수가 다르다(%d자 ↔ %d자)", left.length(), right.length()));
        }

        List<PlateDiff> diffs = diffsOf(left, right);
        if (diffs.size() != 1) {
            return mismatch(reserved, recognized, rawText, distance, diffs,
                    detectConfidence, ocrConfidence,
                    diffs.size() + "자리가 다르다");
        }

        PlateDiff only = diffs.get(0);
        if (!only.substitutable()) {
            return mismatch(reserved, recognized, rawText, distance, diffs,
                    detectConfidence, ocrConfidence,
                    "치환 후보가 아닌 차이 — " + only.describe());
        }

        return new PlateMatchResult(MatchVerdict.LIKELY, reserved, recognized,
                text(rawText), distance, diffs, detectConfidence, ocrConfidence,
                "한 글자 차이, 담당자 확인 필요 — " + only.describe());
    }

    /** 판독 불가 사유를 돌려준다. 읽을 수 있으면 null. */
    private String unreadableReason(String recognized, double detectConfidence,
                                    double ocrConfidence) {
        if (recognized.isEmpty()) {
            return "번호판에서 문자를 추출하지 못했다";
        }
        if (!thresholds.detectUsable(detectConfidence)) {
            return String.format("탐지 신뢰도 부족(%.2f < %.2f)",
                    detectConfidence, thresholds.detectMin());
        }
        if (!thresholds.ocrUsable(ocrConfidence)) {
            return String.format("인식 신뢰도 부족(%.2f < %.2f)",
                    ocrConfidence, thresholds.ocrMin());
        }
        return null;
    }

    private PlateMatchResult mismatch(String reserved, String recognized, String rawText,
                                      int distance, List<PlateDiff> diffs,
                                      double detectConfidence, double ocrConfidence,
                                      String reason) {
        return new PlateMatchResult(MatchVerdict.MISMATCH, reserved, recognized,
                text(rawText), distance, diffs, detectConfidence, ocrConfidence, reason);
    }

    /**
     * 비교용 형태로 다듬는다.
     *
     * <p>1장의 {@code PlateNumbers.normalize} 는 O 를 0 으로, S 를 5 로 접는다.
     * 표준형을 만들 때는 그게 맞지만 비교할 때는 증거가 사라진다. 그래서 비교용
     * 형태에서는 기호와 지역명만 떼고 영문자는 그대로 남긴다. 대소문자도 접지
     * 않는다. 소문자 b 는 6 의 오인식이고 대문자 B 는 8 의 오인식이라서, 둘을
     * 같은 글자로 만들면 혼동 묶음이 뒤섞인다.</p>
     */
    public static String compareForm(String raw) {
        if (raw == null) {
            return "";
        }
        String cleaned = NOISE.matcher(raw.trim()).replaceAll("");
        for (String region : REGIONS) {
            if (cleaned.startsWith(region)) {
                cleaned = cleaned.substring(region.length());
                break;
            }
        }
        StringBuilder builder = new StringBuilder(cleaned.length());
        for (char ch : cleaned.toCharArray()) {
            if (Character.isLetterOrDigit(ch)) {
                builder.append(ch);
            }
        }
        return builder.toString();
    }

    /** 같은 길이인 두 문자열의 자리별 차이를 모은다. */
    private static List<PlateDiff> diffsOf(String left, String right) {
        List<PlateDiff> diffs = new ArrayList<>();
        for (int index = 0; index < left.length(); index++) {
            char a = left.charAt(index);
            char b = right.charAt(index);
            if (a == b) {
                continue;
            }
            diffs.add(new PlateDiff(index, a, b, kindOf(a, b)));
        }
        return diffs;
    }

    /** 차이의 성격을 정한다. 한글이 끼면 무조건 HANGUL 이다. */
    private static PlateDiff.DiffKind kindOf(char a, char b) {
        if (ConfusableChars.isHangul(a) || ConfusableChars.isHangul(b)) {
            return PlateDiff.DiffKind.HANGUL;
        }
        if (ConfusableChars.sameClass(a, b)) {
            return PlateDiff.DiffKind.CONFUSABLE;
        }
        if (ConfusableChars.bothDigits(a, b)) {
            return PlateDiff.DiffKind.DIGIT;
        }
        return PlateDiff.DiffKind.OTHER;
    }

    /** 레벤슈타인 편집 거리. 자리 수가 다른 경우의 거리 보고에 쓴다. */
    public static int editDistance(String left, String right) {
        int[] previous = new int[right.length() + 1];
        int[] current = new int[right.length() + 1];
        for (int j = 0; j <= right.length(); j++) {
            previous[j] = j;
        }
        for (int i = 1; i <= left.length(); i++) {
            current[0] = i;
            for (int j = 1; j <= right.length(); j++) {
                int cost = left.charAt(i - 1) == right.charAt(j - 1) ? 0 : 1;
                current[j] = Math.min(Math.min(current[j - 1] + 1, previous[j] + 1),
                        previous[j - 1] + cost);
            }
            int[] swap = previous;
            previous = current;
            current = swap;
        }
        return previous[right.length()];
    }

    private static String text(String raw) {
        return raw == null ? "" : raw.trim();
    }

    public MatchThresholds thresholds() {
        return thresholds;
    }
}
