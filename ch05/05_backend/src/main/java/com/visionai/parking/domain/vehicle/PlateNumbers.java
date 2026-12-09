package com.visionai.parking.domain.vehicle;

import com.visionai.parking.common.BusinessException;
import com.visionai.parking.common.CommonErrorCode;

import java.util.List;
import java.util.regex.Pattern;

/**
 * 차량번호 정규화·검증 유틸리티(자바 쪽 구현).
 *
 * <p>AI 서버의 plate_rules.py 와 같은 규칙을 적용한다. 업무 서버도 독립적으로
 * 검증해야 하는 이유는, 번호가 AI 인식이 아니라 관리자 수기 입력으로도
 * 들어오기 때문이다.</p>
 */
public final class PlateNumbers {

    /** 2006년 이후 신형: 12가3456 */
    private static final Pattern NEW_2DIGIT = Pattern.compile("^\\d{2}[가-힣]\\d{4}$");
    /** 2019년 이후 신형: 123가4567 */
    private static final Pattern NEW_3DIGIT = Pattern.compile("^\\d{3}[가-힣]\\d{4}$");
    /** 구형 지역 포함: 서울12가3456 */
    private static final Pattern OLD_REGION =
            Pattern.compile("^[가-힣]{2}\\d{2}[가-힣]\\d{4}$");

    /** 제거 대상 기호 */
    private static final Pattern NOISE = Pattern.compile("[\\s\\-_.·,:;'\"()\\[\\]/\\\\]");

    /** 구형 번호판의 지역명 */
    private static final List<String> REGIONS = List.of(
            "서울", "부산", "대구", "인천", "광주", "대전", "울산", "세종",
            "경기", "강원", "충북", "충남", "전북", "전남", "경북", "경남", "제주");

    private PlateNumbers() {
    }

    /**
     * 공백·기호를 제거하고 숫자 자리의 알파벳 오인식을 숫자로 바꾼다.
     *
     * @param raw OCR 결과 또는 사용자 입력
     * @return 정규화된 차량번호(실패 시 빈 문자열)
     */
    public static String normalize(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String cleaned = NOISE.matcher(raw.trim()).replaceAll("");
        StringBuilder builder = new StringBuilder(cleaned.length());

        for (char ch : cleaned.toCharArray()) {
            if (ch >= '가' && ch <= '힣') {
                builder.append(ch);                 // 용도 문자는 그대로 둔다
            } else if (Character.isDigit(ch)) {
                builder.append(ch);
            } else {
                char converted = toDigit(ch);        // O -> 0, I -> 1 ...
                if (converted != 0) {
                    builder.append(converted);
                }
            }
        }
        return builder.toString();
    }

    /** OCR이 자주 혼동하는 알파벳을 숫자로 바꾼다. 해당 없으면 0을 돌려준다. */
    private static char toDigit(char ch) {
        return switch (Character.toUpperCase(ch)) {
            case 'O', 'D', 'Q' -> '0';
            case 'I', 'L', '|' -> '1';
            case 'Z' -> '2';
            case 'E' -> '3';
            case 'A' -> '4';
            case 'S' -> '5';
            case 'G' -> '6';
            case 'T' -> '7';
            case 'B' -> '8';
            default -> 0;
        };
    }

    /** 표준 번호판 형식인지 검사한다. */
    public static boolean isValid(String plateNumber) {
        if (plateNumber == null) {
            return false;
        }
        String value = normalize(plateNumber);
        return NEW_2DIGIT.matcher(value).matches()
                || NEW_3DIGIT.matcher(value).matches()
                || (OLD_REGION.matcher(value).matches() && hasRegion(value));
    }

    private static boolean hasRegion(String value) {
        return REGIONS.stream().anyMatch(value::startsWith);
    }

    /** 지역명을 떼어 낸 핵심 번호를 돌려준다. 비교·중복 검사에 사용한다. */
    public static String core(String plateNumber) {
        String value = normalize(plateNumber);
        for (String region : REGIONS) {
            if (value.startsWith(region)) {
                return value.substring(region.length());
            }
        }
        return value;
    }

    /** 두 차량번호가 같은 차량을 가리키는지 비교한다. */
    /**
     * 정규화한 뒤 형식을 검사하고, 어긋나면 업무 예외를 던진다.
     *
     * <p>5장에서 더한 것이다. 엔티티 생성자마다 {@code isValid} 를 부르고
     * 직접 예외를 던지는 코드가 반복돼, 그 세 줄을 여기로 옮겼다. 검증과
     * 정규화를 한 번에 끝내므로 호출하는 쪽은 돌려받은 값만 쓰면 된다.</p>
     *
     * @param raw 사용자 입력 또는 OCR 결과
     * @return 정규화된 차량번호
     * @throws BusinessException 형식이 올바르지 않을 때
     */
    public static String requireValid(String raw) {
        String normalized = normalize(raw);
        if (!isValid(normalized)) {
            throw new BusinessException(CommonErrorCode.INVALID_PLATE_NUMBER,
                    "차량번호 형식이 올바르지 않습니다: " + raw);
        }
        return normalized;
    }

    public static boolean isSame(String left, String right) {
        String a = core(left);
        String b = core(right);
        return !a.isEmpty() && a.equals(b);
    }
}
