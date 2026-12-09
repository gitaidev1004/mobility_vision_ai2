package com.visionai.parking.domain.rental.match;

import java.util.List;

/**
 * OCR 이 서로 혼동하는 문자 묶음.
 *
 * <p>중요한 제약이 하나 있다. <b>한글은 어떤 경우에도 치환 후보로 쓰지
 * 않는다.</b> 번호판의 한글 한 글자는 용도(자가용·영업용·렌터카)와 차량을
 * 식별하는 핵심 자리다. '가'와 '거'를 혼동 가능하다고 보면 전혀 다른 차를
 * 같은 차로 판정하게 되고, 그 사고는 되돌릴 수 없다.</p>
 */
public final class ConfusableChars {

    /** 글자 모양이 닮아 OCR 이 서로 바꿔 읽는 묶음(영문·기호·숫자) */
    private static final List<String> CLASSES = List.of(
            "0OoDQ",
            "1Il|!",
            "5Ss",
            "8B",
            "6Gb",
            "2Zz");

    private ConfusableChars() {
    }

    /** 한글(용도 문자)인지 판별한다. */
    public static boolean isHangul(char ch) {
        return ch >= '가' && ch <= '힣';
    }

    /**
     * 두 문자가 같은 혼동 묶음에 속하는지 본다.
     *
     * @return 한쪽이라도 한글이면 항상 false
     */
    public static boolean sameClass(char left, char right) {
        if (isHangul(left) || isHangul(right)) {
            return false;
        }
        for (String group : CLASSES) {
            if (group.indexOf(left) >= 0 && group.indexOf(right) >= 0) {
                return true;
            }
        }
        return false;
    }

    /** 두 문자가 속한 혼동 묶음의 이름을 돌려준다. 없으면 빈 문자열. */
    public static String classOf(char left, char right) {
        if (!sameClass(left, right)) {
            return "";
        }
        for (String group : CLASSES) {
            if (group.indexOf(left) >= 0 && group.indexOf(right) >= 0) {
                return group.charAt(0) + "류";
            }
        }
        return "";
    }

    /** 숫자 자리끼리의 한 글자 차이인지 본다. */
    public static boolean bothDigits(char left, char right) {
        return Character.isDigit(left) && Character.isDigit(right);
    }
}
