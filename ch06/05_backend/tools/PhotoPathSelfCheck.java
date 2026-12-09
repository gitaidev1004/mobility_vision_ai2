import java.util.UUID;

import com.visionai.parking.domain.rental.RentalRuleException;
import com.visionai.parking.domain.rental.handover.HandoverType;
import com.visionai.parking.domain.rental.inspection.InspectionItem;
import com.visionai.parking.domain.rental.photo.PhotoPathRule;

/**
 * 사진 경로 규칙의 자기 검증 하네스.
 *
 * <p>경로 규칙은 권한 검사의 근거가 되므로, 경로 조작 문자열이 통과하지 않는지를
 * 반드시 확인해야 한다. 상대 경로(..)가 한 번이라도 통과하면 다른 계약의 사진을
 * 내려받을 수 있다.</p>
 */
public final class PhotoPathSelfCheck {

    private static int pass;
    private static int fail;

    public static void main(String[] args) {
        UUID fileId = UUID.fromString("7b1f2c3d-4e5a-4b6c-8d9e-0f1a2b3c4d5e");

        String pickup = PhotoPathRule.build("RC-2026-0001", HandoverType.PICKUP,
                InspectionItem.EXTERIOR_FRONT, fileId);
        System.out.println("인수 사진 경로 : " + pickup);
        String ret = PhotoPathRule.build("RC-2026-0001", HandoverType.RETURN,
                InspectionItem.EXTERIOR_FRONT, fileId);
        System.out.println("반납 사진 경로 : " + ret);
        System.out.println("짝 경로 앞부분 : " + PhotoPathRule.counterpartPrefix(pickup));
        System.out.println();

        ok("경로 형식 통과", PhotoPathRule.valid(pickup));
        ok("계약 번호 추출", "RC-2026-0001".equals(PhotoPathRule.contractNoOf(pickup)));
        ok("인수→반납 짝 경로",
                PhotoPathRule.counterpartPrefix(pickup)
                        .equals("RC-2026-0001/RETURN/exterior_front"));
        ok("반납→인수 짝 경로",
                PhotoPathRule.counterpartPrefix(ret)
                        .equals("RC-2026-0001/PICKUP/exterior_front"));
        ok("항목 경로는 소문자",
                pickup.contains("/exterior_front/"));
        ok("파일명은 uuid.jpg", pickup.endsWith(fileId + ".jpg"));

        reject("상위 경로 탈출", "RC-2026-0001/PICKUP/../../etc/passwd");
        reject("계약 번호 형식 위반", "RC-26-1/PICKUP/tire/" + fileId + ".jpg");
        reject("구분 값 위반", "RC-2026-0001/PICK/tire/" + fileId + ".jpg");
        reject("확장자 위반", "RC-2026-0001/PICKUP/tire/" + fileId + ".exe");
        reject("UUID 아님", "RC-2026-0001/PICKUP/tire/photo1.jpg");
        reject("깊이 부족", "RC-2026-0001/PICKUP/" + fileId + ".jpg");
        reject("빈 경로", "");
        reject("null 경로", null);

        rejectBuild("계약 번호가 비정상", null);
        rejectBuild("계약 번호 자릿수", "RC-2026-1");

        System.out.printf("%n총 %d건 중 성공 %d건, 실패 %d건%n", pass + fail, pass, fail);
    }

    private static void ok(String note, boolean condition) {
        report(note, condition, condition ? "통과" : "조건 불일치");
    }

    private static void reject(String note, String path) {
        boolean blocked = !PhotoPathRule.valid(path);
        report(note, blocked, blocked ? "거부" : "통과되어 버렸다");
    }

    private static void rejectBuild(String note, String contractNo) {
        try {
            PhotoPathRule.build(contractNo, HandoverType.PICKUP,
                    InspectionItem.TIRE, UUID.randomUUID());
            report(note, false, "거부되지 않았다");
        } catch (RentalRuleException error) {
            report(note, "PHOTO_PATH_INVALID".equals(error.code()),
                    "거부 " + error.code());
        }
    }

    private static void report(String note, boolean good, String detail) {
        if (good) {
            pass++;
        } else {
            fail++;
        }
        System.out.printf("  %-20s %-4s %s%n", note, good ? "PASS" : "FAIL", detail);
    }

    private PhotoPathSelfCheck() {
    }
}
