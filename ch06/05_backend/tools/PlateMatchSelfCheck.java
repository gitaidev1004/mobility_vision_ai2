import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.visionai.parking.domain.rental.match.MatchVerdict;
import com.visionai.parking.domain.rental.match.PlateMatchPolicy;
import com.visionai.parking.domain.rental.match.PlateMatchResult;

/**
 * 번호 비교 판정기의 경계값 자기 검증 하네스.
 *
 * <p>스프링을 올리지 않고 JDK 만으로 돌린다. 인자 없이 실행하면 경계값 표를
 * 출력하고, {@code --vectors <경로>} 를 주면 같은 입력과 결과를 탭 구분 파일로
 * 떨어뜨린다. 그 파일을 파이썬 구현이 읽어 같은 답을 내는지 교차 검증한다.</p>
 */
public final class PlateMatchSelfCheck {

    /** 경계값 한 건 */
    record Case(String note, String reserved, String raw,
                double detect, double ocr, MatchVerdict expected) {
    }

    private static final List<Case> CASES = List.of(
            new Case("완전 일치, 신뢰도 충분", "12가3456", "12가3456", 0.91, 0.93, MatchVerdict.EXACT),
            new Case("자동 기준 정각 경계", "12가3456", "12가3456", 0.70, 0.80, MatchVerdict.EXACT),
            new Case("공백 섞인 OCR 결과", "12가3456", "12가 3456", 0.88, 0.90, MatchVerdict.EXACT),
            new Case("하이픈 섞인 OCR 결과", "12가3456", "12-가-3456", 0.85, 0.87, MatchVerdict.EXACT),
            new Case("앞뒤 공백만 있는 입력", "12가3456", "  12가3456  ", 0.90, 0.90, MatchVerdict.EXACT),
            new Case("예약은 구형, 인식은 신형", "서울12가3456", "12가3456", 0.90, 0.88, MatchVerdict.EXACT),
            new Case("지역명만 다른 구형 번호", "서울12가3456", "부산12가3456", 0.90, 0.88, MatchVerdict.EXACT),
            new Case("S를 5로 접는 정규화", "12가3455", "12가345S", 0.91, 0.89, MatchVerdict.EXACT),
            new Case("O를 0으로 접는 정규화", "12가3450", "12가345O", 0.91, 0.89, MatchVerdict.EXACT),
            new Case("렌터카 용도 문자 허", "12허3456", "12허3456", 0.91, 0.89, MatchVerdict.EXACT),
            new Case("탐지 신뢰도 자동 기준 미달", "12가3456", "12가3456", 0.69, 0.95, MatchVerdict.LIKELY),
            new Case("인식 신뢰도 자동 기준 미달", "12가3456", "12가3456", 0.95, 0.79, MatchVerdict.LIKELY),
            new Case("탐지 최소 기준 정각", "12가3456", "12가3456", 0.35, 0.95, MatchVerdict.LIKELY),
            new Case("인식 최소 기준 정각", "12가3456", "12가3456", 0.90, 0.45, MatchVerdict.LIKELY),
            new Case("끝자리 숫자 한 글자 차이", "12가3456", "12가3455", 0.92, 0.88, MatchVerdict.LIKELY),
            new Case("가운데 숫자 한 글자 차이", "12가3456", "12가3406", 0.92, 0.88, MatchVerdict.LIKELY),
            new Case("앞자리 숫자 한 글자 차이", "12가3456", "72가3456", 0.92, 0.88, MatchVerdict.LIKELY),
            new Case("소문자 b는 6의 오인식", "12가3456", "12가345b", 0.91, 0.89, MatchVerdict.LIKELY),
            new Case("소문자 l은 1의 오인식", "12가3451", "12가345l", 0.91, 0.89, MatchVerdict.EXACT),
            new Case("용도 문자가 다르다", "12가3456", "12나3456", 0.93, 0.91, MatchVerdict.MISMATCH),
            new Case("렌터카 허와 하", "12허3456", "12하3456", 0.93, 0.90, MatchVerdict.MISMATCH),
            new Case("뒤 네 자리가 전부 다르다", "12가3456", "12가5678", 0.93, 0.91, MatchVerdict.MISMATCH),
            new Case("두 자리가 바뀌었다", "12가3456", "12가3465", 0.93, 0.91, MatchVerdict.MISMATCH),
            new Case("신형 세 자리 번호판", "12가3456", "123가4567", 0.90, 0.90, MatchVerdict.MISMATCH),
            new Case("한 글자 더 읽었다", "12가3456", "12가34566", 0.90, 0.90, MatchVerdict.MISMATCH),
            new Case("B는 8의 오인식이라 6과 다르다", "12가3456", "12가345B", 0.91, 0.89, MatchVerdict.MISMATCH),
            new Case("번호판 문자 추출 실패", "12가3456", "", 0.90, 0.90, MatchVerdict.UNREADABLE),
            new Case("OCR 결과가 null", "12가3456", null, 0.90, 0.90, MatchVerdict.UNREADABLE),
            new Case("탐지 신뢰도 부족", "12가3456", "12가3456", 0.30, 0.95, MatchVerdict.UNREADABLE),
            new Case("인식 신뢰도 부족", "12가3456", "12가3456", 0.90, 0.44, MatchVerdict.UNREADABLE),
            new Case("둘 다 부족하면 탐지부터", "12가3456", "12가3456", 0.34, 0.40, MatchVerdict.UNREADABLE),
            new Case("기호만 읽힌 경우", "12가3456", "--.--", 0.88, 0.60, MatchVerdict.UNREADABLE));

    public static void main(String[] args) throws IOException {
        PlateMatchPolicy policy = new PlateMatchPolicy();
        List<String> vectors = new ArrayList<>();
        int pass = 0;

        for (int index = 0; index < CASES.size(); index++) {
            Case item = CASES.get(index);
            PlateMatchResult result =
                    policy.judge(item.reserved(), item.raw(), item.detect(), item.ocr());
            boolean ok = result.verdict() == item.expected();
            pass += ok ? 1 : 0;
            System.out.printf("[%2d] %-26s 기대 %-10s 결과 %-10s %s%n",
                    index + 1, item.note(), item.expected(), result.verdict(),
                    ok ? "PASS" : "FAIL");
            if (!ok) {
                System.out.printf("     사유: %s%n", result.reason());
            }
            vectors.add(String.join("\t",
                    item.reserved(),
                    item.raw() == null ? "<null>" : item.raw(),
                    String.format("%.2f", item.detect()),
                    String.format("%.2f", item.ocr()),
                    result.verdict().name(),
                    String.valueOf(result.editDistance()),
                    item.note()));
        }

        System.out.printf("총 %d건 중 성공 %d건, 실패 %d건%n",
                CASES.size(), pass, CASES.size() - pass);
        printDetail(policy, "12가3456", "12가3455", 0.92, 0.88);
        printDetail(policy, "12가3456", "12나3456", 0.93, 0.91);

        if (args.length >= 2 && "--vectors".equals(args[0])) {
            Path out = Path.of(args[1]);
            Files.createDirectories(out.getParent());
            try (PrintWriter writer = new PrintWriter(
                    Files.newBufferedWriter(out, StandardCharsets.UTF_8))) {
                writer.println("reserved\traw\tdetect\tocr\tverdict\tdistance\tnote");
                vectors.forEach(writer::println);
            }
            System.out.printf("교차 검증 벡터 %d건을 %s 에 기록했다%n", vectors.size(), out);
        }
    }

    /** 확인 요청 화면에 그대로 내보낼 설명을 눈으로 확인한다. */
    private static void printDetail(PlateMatchPolicy policy, String reserved, String raw,
                                    double detect, double ocr) {
        PlateMatchResult result = policy.judge(reserved, raw, detect, ocr);
        System.out.printf("%n예약 %s / 인식 %s → %s%n", reserved, raw, result.verdict());
        System.out.printf("  사유     : %s%n", result.reason());
        System.out.printf("  차이     : %s%n", result.diffSummary());
        System.out.printf("  편집거리 : %d, 확인 요청 생성 %s%n",
                result.editDistance(), result.needsReview() ? "필요" : "불필요");
    }

    private PlateMatchSelfCheck() {
    }
}
