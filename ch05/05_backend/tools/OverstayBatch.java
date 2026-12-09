import com.visionai.parking.domain.charging.occupancy.ChargerKind;
import com.visionai.parking.domain.charging.occupancy.OverstayDecision;
import com.visionai.parking.domain.charging.occupancy.OverstayPolicy;
import com.visionai.parking.domain.charging.occupancy.OverstayRequest;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;

/**
 * 표준 입력으로 들어온 판정 입력을 한 번에 처리한다.
 *
 * <p>통합 시나리오를 파이썬으로 짜면 판정만 자바에 있어 난감해진다. 같은
 * 규칙을 파이썬으로 한 번 더 구현하면 두 구현이 조금씩 어긋나기 시작하고,
 * 그 어긋남을 아무도 모른 채 몇 달이 간다. 판정은 한 군데에만 두고, 다른
 * 언어에서는 프로세스를 불러 쓰는 쪽이 낫다.</p>
 *
 * <p>입력 형식(탭 구분, 한 줄에 한 건)</p>
 * <pre>
 * 라벨 \t FAST|SLOW \t 종료시각|- \t 관측시각|- \t 현재시각 \t 누락초 \t 확인여부 \t 등록여부
 * </pre>
 *
 * <p>출력 형식(탭 구분)</p>
 * <pre>
 * 라벨 \t 판정 \t 체류분 \t 허용분 \t 초과분 \t 금액 \t 사유
 * </pre>
 *
 * <pre>
 * javac -encoding UTF-8 -d build/selfcheck \
 *     src/main/java/com/visionai/parking/domain/charging/occupancy/*.java \
 *     tools/OverstayBatch.java
 * java -Dstdout.encoding=UTF-8 -cp build/selfcheck OverstayBatch &lt; inputs.tsv
 * </pre>
 */
public final class OverstayBatch {

    public static void main(String[] args) throws Exception {
        OverstayPolicy policy = OverstayPolicy.withDefaults();
        BufferedReader reader = new BufferedReader(
                new InputStreamReader(System.in, StandardCharsets.UTF_8));

        String line;
        int count = 0;
        while ((line = reader.readLine()) != null) {
            if (line.isBlank() || line.startsWith("#")) {
                continue;
            }
            String[] cell = line.split("\t", -1);
            if (cell.length < 8) {
                System.err.printf("열이 모자란 줄은 건너뛴다: %s%n", line);
                continue;
            }
            OverstayRequest request = new OverstayRequest(
                    ChargerKind.of(cell[1]),
                    time(cell[2]),
                    time(cell[3]),
                    time(cell[4]),
                    Integer.parseInt(cell[5].trim()),
                    flag(cell[6]),
                    flag(cell[7]));
            OverstayDecision decision = policy.judge(request);
            System.out.printf("%s\t%s\t%d\t%d\t%d\t%d\t%s%n",
                    cell[0], decision.verdict(), decision.dwellMinutes(),
                    decision.graceMinutes(), decision.overMinutes(),
                    decision.feeAmount(), decision.reason());
            count++;
        }
        System.err.printf("판정 %d건 처리%n", count);
    }

    /** '-' 를 null 로 받는다. 종료 시각이 없는 상태를 그대로 넘기기 위해서다. */
    private static OffsetDateTime time(String raw) {
        String value = raw.trim();
        if (value.isEmpty() || value.equals("-") || value.equals("null")) {
            return null;
        }
        return OffsetDateTime.parse(value);
    }

    private static boolean flag(String raw) {
        String value = raw.trim().toLowerCase();
        return value.equals("1") || value.equals("y") || value.equals("true");
    }
}
