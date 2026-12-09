package com.visionai.parking.domain.rental.match;

/**
 * 두 차량번호가 어느 자리에서 어떻게 달랐는지 기록한다.
 *
 * <p>판정만 남기고 차이를 버리면, 확인 요청을 받은 담당자가 무엇을 봐야
 * 하는지 알 수 없다. 화면에는 "세 번째 숫자가 5 인지 6 인지 확인" 처럼
 * 자리까지 찍어 주어야 2초 만에 끝난다.</p>
 *
 * @param index        0부터 세는 글자 위치
 * @param reservedChar 예약 번호의 그 자리 문자
 * @param readChar     인식 번호의 그 자리 문자
 * @param kind         차이의 성격
 */
public record PlateDiff(int index, char reservedChar, char readChar, DiffKind kind) {

    /** 차이의 성격. 치환 후보로 삼아도 되는지가 여기서 갈린다. */
    public enum DiffKind {
        /** 글자 모양이 닮은 묶음(0↔O, 5↔S 등) */
        CONFUSABLE,
        /** 숫자끼리의 한 자리 차이 */
        DIGIT,
        /** 용도 문자(한글)가 다르다. 절대 같은 차로 보지 않는다. */
        HANGUL,
        /** 그 밖의 차이 */
        OTHER
    }

    /** 사람이 읽을 한 줄 설명을 만든다. */
    public String describe() {
        String position = (index + 1) + "번째 글자";
        return switch (kind) {
            case CONFUSABLE -> position + " " + reservedChar + " ↔ " + readChar
                    + " (혼동 " + ConfusableChars.classOf(reservedChar, readChar) + ")";
            case DIGIT -> position + " " + reservedChar + " ↔ " + readChar + " (숫자 차이)";
            case HANGUL -> position + " " + reservedChar + " ↔ " + readChar + " (용도 문자 불일치)";
            case OTHER -> position + " " + reservedChar + " ↔ " + readChar;
        };
    }

    /** 이 차이가 치환 후보가 될 수 있는가. 한글이면 영원히 아니다. */
    public boolean substitutable() {
        return kind == DiffKind.CONFUSABLE || kind == DiffKind.DIGIT;
    }
}
