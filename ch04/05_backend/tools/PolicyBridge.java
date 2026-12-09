import com.visionai.parking.domain.occupancy.policy.OccupancyPolicy;
import com.visionai.parking.domain.occupancy.policy.OccupancyReading;
import com.visionai.parking.domain.occupancy.policy.SlotPolygon;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * 파이썬 판정기와 결과를 맞춰 보기 위한 최소 하네스.
 *
 * <p>표준 입력으로 받은 JSON 을 판정해 표준 출력으로 JSON 을 돌려준다.
 * Jackson 같은 라이브러리를 쓰지 않는 이유는 단 하나, 이 하네스가 의존성
 * 없이 돌아야 하기 때문이다. 입력 형식이 숫자 배열뿐이라 손으로 긁어도
 * 스무 줄이면 끝난다.</p>
 *
 * <pre>
 * java -cp build/selfcheck PolicyBridge &lt; cases.json
 * </pre>
 */
public final class PolicyBridge {

    public static void main(String[] args) throws IOException {
        String input = readAll(System.in);
        List<List<Double>> numbers = parseNumberGroups(input);
        OccupancyPolicy policy = new OccupancyPolicy();

        StringBuilder out = new StringBuilder("[");
        for (int index = 0; index < numbers.size(); index++) {
            // 한 경우당 숫자 20개: 면1 8개, 면2 8개, 박스 4개
            List<Double> values = numbers.get(index);
            SlotPolygon first = polygon(values, 0);
            SlotPolygon second = polygon(values, 8);
            SlotPolygon.Box box = new SlotPolygon.Box(
                    values.get(16), values.get(17),
                    values.get(18), values.get(19));
            List<OccupancyReading> readings = policy.evaluate(
                    List.of("A-01", "A-02"), List.of(first, second),
                    List.of(box));
            if (index > 0) {
                out.append(',');
            }
            out.append("{\"ioa\":[")
                    .append(round(first.intersectionOverArea(box))).append(',')
                    .append(round(second.intersectionOverArea(box)))
                    .append("],\"iou\":[")
                    .append(round(first.intersectionOverUnion(box))).append(',')
                    .append(round(second.intersectionOverUnion(box)))
                    .append("],\"state\":[\"")
                    .append(readings.get(0).state()).append("\",\"")
                    .append(readings.get(1).state())
                    .append("\"],\"straddling\":[")
                    .append(readings.get(0).straddling()).append(',')
                    .append(readings.get(1).straddling())
                    .append("],\"merged\":[")
                    .append(readings.get(0).merged()).append(',')
                    .append(readings.get(1).merged())
                    .append("]}");
        }
        out.append(']');
        System.out.println(out);
    }

    private static SlotPolygon polygon(List<Double> values, int from) {
        double[] flat = new double[8];
        for (int index = 0; index < 8; index++) {
            flat[index] = values.get(from + index);
        }
        return SlotPolygon.of(flat);
    }

    /** 소수 9자리에서 끊는다. 파이썬 쪽도 같은 자리에서 끊는다. */
    private static String round(double value) {
        return String.format("%.9f", value);
    }

    private static String readAll(InputStream stream) throws IOException {
        return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
    }

    /**
     * 최상위 배열의 원소마다 숫자를 순서대로 긁어 모은다.
     *
     * <p>키 이름은 쓰지 않고 숫자 등장 순서만 본다. 입력을 만드는 쪽이 같은
     * 파일이므로 순서가 어긋날 일이 없고, 파서가 짧아진다.</p>
     */
    private static List<List<Double>> parseNumberGroups(String text) {
        List<List<Double>> groups = new ArrayList<>();
        List<Double> current = null;
        int depth = 0;
        int index = 0;
        while (index < text.length()) {
            char ch = text.charAt(index);
            if (ch == '{') {
                depth++;
                if (depth == 1) {
                    current = new ArrayList<>();
                }
                index++;
            } else if (ch == '}') {
                depth--;
                if (depth == 0 && current != null) {
                    groups.add(current);
                    current = null;
                }
                index++;
            } else if (current != null
                    && (ch == '-' || ch == '.' || Character.isDigit(ch))) {
                int end = index;
                while (end < text.length()
                        && (text.charAt(end) == '-' || text.charAt(end) == '.'
                        || text.charAt(end) == 'e' || text.charAt(end) == 'E'
                        || Character.isDigit(text.charAt(end)))) {
                    end++;
                }
                current.add(Double.parseDouble(text.substring(index, end)));
                index = end;
            } else {
                index++;
            }
        }
        return groups;
    }

    private PolicyBridge() {
    }
}
