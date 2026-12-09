import com.visionai.parking.domain.vehicle.PlateNumbers;
import com.visionai.parking.domain.vehicle.VehicleUsage;

/**
 * 차량번호 규칙을 JDK 만으로 점검하는 자체 검사 하네스.
 *
 * <p>Gradle 과 스프링 컨텍스트 없이 돌아가므로, 규칙을 한 줄 고칠 때마다
 * 몇 초 안에 전체 경계값을 다시 확인할 수 있다. 파이썬 쪽
 * {@code 03_detect_ocr/test_plate_rules.py} 와 같은 사례를 쓰므로,
 * 두 출력을 나란히 놓으면 양쪽 규칙이 어긋났는지 바로 드러난다.</p>
 *
 * <pre>
 * javac -encoding UTF-8 -d build/selfcheck \
 *     src/main/java/com/visionai/parking/domain/vehicle/PlateNumbers.java \
 *     src/main/java/com/visionai/parking/domain/vehicle/VehicleUsage.java \
 *     tools/PlateSelfCheck.java
 * java -cp build/selfcheck PlateSelfCheck
 * </pre>
 */
public final class PlateSelfCheck {

    private static int passed;
    private static int failed;

    private PlateSelfCheck() {
    }

    public static void main(String[] args) {
        System.out.println("[정규화] OCR 원본 -> 표준 형식");
        normalize("12가3456", "12가3456");
        normalize(" 12 가 3456 ", "12가3456");
        normalize("12-가-3456", "12가3456");
        normalize("12가34S6", "12가3456");
        normalize("I2가3456", "12가3456");
        normalize("12가34O6", "12가3406");
        normalize("서울12가3456", "서울12가3456");
        normalize("123가4567", "123가4567");

        System.out.println();
        System.out.println("[검증] 표준 형식 일치 여부");
        valid("12가3456", true);
        valid("123가4567", true);
        valid("서울12가3456", true);
        valid("12가345", false);
        valid("1234567", false);
        valid("가나다라마", false);

        System.out.println();
        System.out.println("[비교] 지역명을 뗀 동일 차량 판정");
        same("서울12가3456", "12가3456", true);
        same("12가3456", " 12-가-3456 ", true);
        same("12가3456", "12나3456", false);
        same("", "12가3456", false);

        System.out.println();
        System.out.println("[사용구분] 용도 문자 -> 사용 구분");
        usage("12가3456", VehicleUsage.PRIVATE);
        usage("56바1234", VehicleUsage.COMMERCIAL);
        usage("78허5678", VehicleUsage.RENTAL);
        usage("1234567", VehicleUsage.UNKNOWN);

        System.out.println();
        System.out.println("----------------------------------------------------");
        System.out.printf("총 %d건 중 성공 %d건, 실패 %d건%n",
                passed + failed, passed, failed);
        if (failed > 0) {
            System.exit(1);
        }
    }

    private static void normalize(String raw, String expected) {
        report(String.format("%-16s -> %-12s", quote(raw), expected),
                PlateNumbers.normalize(raw), expected);
    }

    private static void valid(String plate, boolean expected) {
        report(String.format("%-16s -> %-12s", quote(plate), expected),
                PlateNumbers.isValid(plate), expected);
    }

    private static void same(String left, String right, boolean expected) {
        report(String.format("%-16s = %-14s", quote(left), quote(right)),
                PlateNumbers.isSame(left, right), expected);
    }

    private static void usage(String plate, VehicleUsage expected) {
        report(String.format("%-16s -> %-12s", quote(plate), expected),
                VehicleUsage.fromPlateNumber(plate), expected);
    }

    private static void report(String label, Object actual, Object expected) {
        boolean ok = actual.equals(expected);
        if (ok) {
            passed++;
        } else {
            failed++;
        }
        System.out.printf("  %s %s%s%n", label, ok ? "PASS" : "FAIL",
                ok ? "" : "  (결과=" + actual + ")");
    }

    private static String quote(String text) {
        return "'" + text + "'";
    }
}
