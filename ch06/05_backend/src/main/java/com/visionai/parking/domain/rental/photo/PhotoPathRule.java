package com.visionai.parking.domain.rental.photo;

import java.util.UUID;
import java.util.regex.Pattern;

import com.visionai.parking.domain.rental.RentalRuleException;
import com.visionai.parking.domain.rental.handover.HandoverType;
import com.visionai.parking.domain.rental.inspection.InspectionItem;

/**
 * 차량 사진 저장 경로 규칙(순수 자바).
 *
 * <pre>
 *   {계약번호}/{PICKUP|RETURN}/{점검항목}/{uuid}.jpg
 *   RC-2026-0001/PICKUP/exterior_front/7b1f....jpg
 * </pre>
 *
 * <p>경로를 규칙으로 못 박아 두면 좋은 점이 셋이다. 첫째, 계약 하나의 사진을
 * 폴더째 묶어 내려받을 수 있다. 둘째, 인수와 반납 사진을 항목 단위로 짝지어
 * 비교 화면을 만들 수 있다. 셋째, 권한 검사를 경로 앞부분만 보고 할 수 있다.</p>
 *
 * <p>파일 이름에 차량번호나 고객 이름을 넣지 않는다. 경로는 로그와 URL 에
 * 남는데, 거기에 개인정보가 섞이면 지우기가 대단히 어려워진다.</p>
 */
public final class PhotoPathRule {

    /** 계약 번호 형식. 경로 조작을 막기 위해 엄격하게 본다. */
    private static final Pattern CONTRACT_NO = Pattern.compile("^RC-\\d{4}-\\d{4}$");

    private static final Pattern PATH = Pattern.compile(
            "^RC-\\d{4}-\\d{4}/(PICKUP|RETURN)/[a-z_]+/[0-9a-f-]{36}\\.jpg$");

    private PhotoPathRule() {
    }

    /** 새 사진의 저장 경로를 만든다. */
    public static String build(String contractNo, HandoverType type,
                               InspectionItem item, UUID fileId) {
        if (contractNo == null || !CONTRACT_NO.matcher(contractNo).matches()) {
            throw new RentalRuleException("PHOTO_PATH_INVALID",
                    "계약 번호 형식이 아니다: " + contractNo);
        }
        if (type == null || item == null || fileId == null) {
            throw new RentalRuleException("PHOTO_PATH_INVALID",
                    "경로를 만들 정보가 모자란다");
        }
        return String.join("/", contractNo, type.pathSegment(),
                item.pathSegment(), fileId + ".jpg");
    }

    /** 규칙에 맞는 경로인지 검사한다. 저장 전과 열람 전에 모두 부른다. */
    public static boolean valid(String path) {
        return path != null && PATH.matcher(path).matches() && !path.contains("..");
    }

    /** 경로에서 계약 번호를 떼어 낸다. 권한 검사에 쓴다. */
    public static String contractNoOf(String path) {
        if (!valid(path)) {
            throw new RentalRuleException("PHOTO_PATH_INVALID", "잘못된 사진 경로다: " + path);
        }
        return path.substring(0, path.indexOf('/'));
    }

    /** 인수 사진 경로를 같은 항목의 반납 사진 경로 앞부분으로 바꾼다. */
    public static String counterpartPrefix(String path) {
        String contractNo = contractNoOf(path);
        String[] parts = path.split("/");
        String other = HandoverType.valueOf(parts[1]) == HandoverType.PICKUP
                ? HandoverType.RETURN.pathSegment() : HandoverType.PICKUP.pathSegment();
        return String.join("/", contractNo, other, parts[2]);
    }
}
