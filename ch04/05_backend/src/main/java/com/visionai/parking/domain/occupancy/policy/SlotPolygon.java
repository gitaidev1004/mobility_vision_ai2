package com.visionai.parking.domain.occupancy.policy;

import java.util.ArrayList;
import java.util.List;

/**
 * 주차면 다각형과 차량 박스의 겹침을 재는 값 객체.
 *
 * <p>AI 서버의 {@code geometry.py} 와 같은 알고리즘을 쓴다. 업무 서버가
 * 같은 계산을 다시 하는 이유는, AI 서버가 보낸 IoA 를 그대로 믿지 않고 면
 * 좌표가 바뀐 뒤에 들어온 지난 스캔을 다시 채점해야 할 때가 있기 때문이다.
 * 카메라를 옮겨 면 좌표를 고치면, 그 전에 쌓인 스캔의 IoA 는 옛 좌표 기준이라
 * 쓸 수 없다.</p>
 *
 * <p>프레임워크에 의존하지 않으므로 JDK 만으로 시험할 수 있다.</p>
 */
public final class SlotPolygon {

    /** 다각형 정점. 화면 좌표(픽셀)다. */
    public record Point(double x, double y) {
    }

    /** 차량 탐지 박스. 축에 평행한 사각형이다. */
    public record Box(double x1, double y1, double x2, double y2) {

        public double left() {
            return Math.min(x1, x2);
        }

        public double right() {
            return Math.max(x1, x2);
        }

        public double top() {
            return Math.min(y1, y2);
        }

        public double bottom() {
            return Math.max(y1, y2);
        }

        public double area() {
            return (right() - left()) * (bottom() - top());
        }
    }

    private final List<Point> points;
    private final double area;

    public SlotPolygon(List<Point> points) {
        if (points == null || points.size() < 3) {
            throw new IllegalArgumentException("주차면은 정점이 3개 이상이어야 한다");
        }
        this.points = List.copyOf(points);
        this.area = shoelace(this.points);
    }

    /** (x1,y1,x2,y2,...) 평면 배열로 만든다. AI 서버 JSON 을 그대로 받을 때 쓴다. */
    public static SlotPolygon of(double... values) {
        if (values.length < 6 || values.length % 2 != 0) {
            throw new IllegalArgumentException("좌표는 (x,y) 짝으로 들어와야 한다");
        }
        List<Point> parsed = new ArrayList<>(values.length / 2);
        for (int index = 0; index < values.length; index += 2) {
            parsed.add(new Point(values[index], values[index + 1]));
        }
        return new SlotPolygon(parsed);
    }

    public double area() {
        return area;
    }

    public List<Point> points() {
        return points;
    }

    /** 신발끈 공식. 정점 순서가 시계 방향이어도 되도록 절댓값을 쓴다. */
    private static double shoelace(List<Point> polygon) {
        double total = 0.0;
        int count = polygon.size();
        for (int index = 0; index < count; index++) {
            Point current = polygon.get(index);
            Point next = polygon.get((index + 1) % count);
            total += current.x() * next.y() - next.x() * current.y();
        }
        return Math.abs(total) / 2.0;
    }

    /**
     * 주차면이 차량 박스에 얼마나 덮였는가(IoA).
     *
     * <p>분모가 주차면 넓이이므로 값이 곧 "이 면의 몇 할이 가려졌는가"다.
     * 차량 크기가 분모에 들어가지 않아 밴이든 경차든 같은 기준으로 읽힌다.</p>
     */
    public double intersectionOverArea(Box box) {
        if (area <= 0.0) {
            return 0.0;
        }
        return Math.min(1.0, intersectionArea(box) / area);
    }

    /**
     * 참고용 IoU. 4.3 (1)에서 IoA 와 비교해 보이기 위해 남겨 둔다.
     *
     * <p>분모에 차량 박스 넓이가 들어가므로, 큰 차가 작은 면을 덮을 때 값이
     * 오히려 떨어진다. 점유 판정에 쓰면 밴을 놓친다.</p>
     */
    public double intersectionOverUnion(Box box) {
        double intersection = intersectionArea(box);
        double union = area + box.area() - intersection;
        return union <= 0.0 ? 0.0 : intersection / union;
    }

    /** 주차면과 박스의 교집합 넓이. */
    public double intersectionArea(Box box) {
        if (disjoint(box)) {
            return 0.0;
        }
        List<Point> clipped = points;
        clipped = clip(clipped, AXIS_X, box.left(), true);
        clipped = clip(clipped, AXIS_X, box.right(), false);
        clipped = clip(clipped, AXIS_Y, box.top(), true);
        clipped = clip(clipped, AXIS_Y, box.bottom(), false);
        return clipped.size() < 3 ? 0.0 : shoelace(clipped);
    }

    /** 겉 사각형끼리 먼저 걸러 낸다. 면이 수백 개일 때 연산을 크게 줄인다. */
    private boolean disjoint(Box box) {
        double minX = Double.MAX_VALUE;
        double minY = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE;
        double maxY = -Double.MAX_VALUE;
        for (Point point : points) {
            minX = Math.min(minX, point.x());
            minY = Math.min(minY, point.y());
            maxX = Math.max(maxX, point.x());
            maxY = Math.max(maxY, point.y());
        }
        return maxX <= box.left() || box.right() <= minX
                || maxY <= box.top() || box.bottom() <= minY;
    }

    private static final int AXIS_X = 0;
    private static final int AXIS_Y = 1;

    /**
     * Sutherland-Hodgman 절단법으로 축에 평행한 경계 하나를 적용한다.
     *
     * <p>처음에는 경계를 술어로 추상화하고 교점을 이분법으로 찾았다. 네 방향의
     * 절단 코드가 한 벌로 끝나 깔끔했지만, 경계값 하네스를 돌리자 IoA 0.550 이
     * 0.5499999 로 나와 점유가 보류로 뒤집혔다. 40회를 반복해도 남는 2의 -40승
     * 오차가 하필 임계값 정각에서 판정을 가르는 것이다.</p>
     *
     * <p>경계가 축에 평행한 네 가지뿐이므로 교점은 일차방정식 한 줄로 정확히
     * 풀린다. 잘린 좌표를 경계값으로 **그대로 대입**하는 것이 요점이다. 비율로
     * 계산한 값을 쓰면 다시 부동소수 오차가 섞인다.</p>
     */
    private static List<Point> clip(List<Point> polygon, int axis,
                                    double bound, boolean keepGreater) {
        if (polygon.isEmpty()) {
            return polygon;
        }
        List<Point> result = new ArrayList<>(polygon.size() + 4);
        int count = polygon.size();
        for (int index = 0; index < count; index++) {
            Point current = polygon.get(index);
            Point next = polygon.get((index + 1) % count);
            boolean currentIn = inside(current, axis, bound, keepGreater);
            boolean nextIn = inside(next, axis, bound, keepGreater);
            if (currentIn) {
                result.add(current);
            }
            if (currentIn != nextIn) {
                result.add(crossing(current, next, axis, bound));
            }
        }
        return result;
    }

    private static boolean inside(Point point, int axis, double bound,
                                  boolean keepGreater) {
        double value = axis == AXIS_X ? point.x() : point.y();
        return keepGreater ? value >= bound : value <= bound;
    }

    /** 변과 경계선의 교점을 정확히 푼다. */
    private static Point crossing(Point start, Point end, int axis,
                                  double bound) {
        double from = axis == AXIS_X ? start.x() : start.y();
        double to = axis == AXIS_X ? end.x() : end.y();
        double span = to - from;
        double ratio = span == 0.0 ? 0.0 : (bound - from) / span;
        if (axis == AXIS_X) {
            return new Point(bound, start.y() + (end.y() - start.y()) * ratio);
        }
        return new Point(start.x() + (end.x() - start.x()) * ratio, bound);
    }
}
