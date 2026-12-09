"""주차면 다각형과 차량 박스의 겹침을 계산하는 기하 모듈.

주차장 천장이나 기둥에 달린 카메라는 주차면을 비스듬히 내려다본다. 따라서
화면 위의 주차면은 직사각형이 아니라 네 변의 길이가 모두 다른 사다리꼴에
가깝다. 주차면을 직사각형으로 근사하면 옆 면까지 영역에 들어와 점유 판정이
흔들리므로, 이 교재는 주차면을 네 점 다각형으로 정의한다.

차량 탐지 결과는 YOLO 가 돌려주는 축에 평행한 사각형(axis-aligned box)이다.
따라서 이 모듈이 풀어야 하는 문제는 "볼록 다각형과 직사각형의 교집합 면적"
하나다. Sutherland-Hodgman 절단법으로 다각형을 사각형의 네 반평면으로 차례로
자르면 교집합 다각형이 남고, 그 면적은 신발끈 공식으로 구한다.

외부 라이브러리에 의존하지 않는다. 같은 규칙을 자바로 한 번 더 구현해
업무 서버에서도 쓰기 때문에, 파이썬 쪽도 numpy 없이 순수 연산만 쓴다.
"""

from __future__ import annotations

Point = tuple[float, float]
Polygon = list[Point]
Rect = tuple[float, float, float, float]   # (x1, y1, x2, y2)


def polygon_area(polygon: Polygon) -> float:
    """신발끈 공식으로 다각형 면적을 구한다.

    점의 나열 순서가 시계 방향이면 음수가 나오므로 절댓값을 취한다. 주차면
    좌표는 라벨링 도구가 돌려주는 순서를 그대로 쓰기 때문에 방향을 믿을 수
    없고, 면적만 필요하므로 방향은 버린다.
    """
    count = len(polygon)
    if count < 3:
        return 0.0
    total = 0.0
    for index in range(count):
        x1, y1 = polygon[index]
        x2, y2 = polygon[(index + 1) % count]
        total += x1 * y2 - x2 * y1
    return abs(total) / 2.0


def rect_to_polygon(rect: Rect) -> Polygon:
    """(x1, y1, x2, y2) 사각형을 네 점 다각형으로 바꾼다."""
    x1, y1, x2, y2 = rect
    left, right = min(x1, x2), max(x1, x2)
    top, bottom = min(y1, y2), max(y1, y2)
    return [(left, top), (right, top), (right, bottom), (left, bottom)]


def rect_area(rect: Rect) -> float:
    """사각형 면적. 좌표가 뒤집혀 들어와도 0 이상이 나오게 한다."""
    x1, y1, x2, y2 = rect
    return abs(x2 - x1) * abs(y2 - y1)


def bbox_of(polygon: Polygon) -> Rect:
    """다각형을 감싸는 최소 사각형. 빠른 사전 판정에 쓴다."""
    xs = [point[0] for point in polygon]
    ys = [point[1] for point in polygon]
    return (min(xs), min(ys), max(xs), max(ys))


def rects_disjoint(left: Rect, right: Rect) -> bool:
    """두 사각형이 전혀 겹치지 않는지 본다.

    주차면이 수백 개인 주차장에서 모든 면과 모든 차량을 절단법으로 돌리면
    프레임당 연산이 수만 번이 된다. 겉 사각형끼리 먼저 걸러 내면 실제 절단은
    인접한 몇 쌍에만 적용된다.
    """
    ax1, ay1, ax2, ay2 = left
    bx1, by1, bx2, by2 = right
    return ax2 <= bx1 or bx2 <= ax1 or ay2 <= by1 or by2 <= ay1


def _clip(polygon: Polygon, axis: int, bound: float,
          keep_greater: bool) -> Polygon:
    """다각형을 축에 평행한 경계 하나로 자른다.

    처음에는 경계를 람다로 받아 교점을 이분법으로 찾았다. 네 방향의 절단
    코드가 한 벌로 끝나 깔끔했지만, 경계값 하네스를 돌리자 IoA 0.550 이
    0.5499999 로 나와 점유가 보류로 뒤집혔다. 2의 -40 승짜리 오차가 하필
    임계값 정각에서 판정을 가른 것이다.

    경계가 축에 평행하므로 교점은 일차방정식으로 정확히 풀린다. 잘린 좌표에
    경계값을 **그대로 대입**하는 것이 요점이다. 비율로 다시 계산하면 부동소수
    오차가 또 섞인다.
    """
    if not polygon:
        return []

    def inside(point: Point) -> bool:
        value = point[axis]
        return value >= bound if keep_greater else value <= bound

    result: Polygon = []
    count = len(polygon)
    for index in range(count):
        current = polygon[index]
        following = polygon[(index + 1) % count]
        current_in = inside(current)
        following_in = inside(following)
        if current_in:
            result.append(current)
        if current_in != following_in:
            result.append(_edge_cross(current, following, axis, bound))
    return result


def _edge_cross(start: Point, end: Point, axis: int, bound: float) -> Point:
    """변과 경계선의 교점을 정확히 구한다."""
    span = end[axis] - start[axis]
    ratio = 0.0 if span == 0.0 else (bound - start[axis]) / span
    if axis == 0:
        return (bound, start[1] + (end[1] - start[1]) * ratio)
    return (start[0] + (end[0] - start[0]) * ratio, bound)


def clip_to_rect(polygon: Polygon, rect: Rect) -> Polygon:
    """볼록 다각형을 사각형으로 잘라 교집합 다각형을 돌려준다."""
    x1, y1, x2, y2 = rect
    left, right = min(x1, x2), max(x1, x2)
    top, bottom = min(y1, y2), max(y1, y2)
    clipped = list(polygon)
    clipped = _clip(clipped, 0, left, True)
    clipped = _clip(clipped, 0, right, False)
    clipped = _clip(clipped, 1, top, True)
    clipped = _clip(clipped, 1, bottom, False)
    return clipped


def intersection_area(polygon: Polygon, rect: Rect) -> float:
    """주차면 다각형과 차량 박스의 교집합 면적."""
    if rects_disjoint(bbox_of(polygon), rect):
        return 0.0
    return polygon_area(clip_to_rect(polygon, rect))


def ioa(polygon: Polygon, rect: Rect) -> float:
    """IoA(Intersection over Area of slot) — 주차면이 얼마나 덮였는가.

    분모가 주차면 면적이므로 "이 면의 몇 할이 가려졌는가"를 바로 읽을 수
    있다. 차량 크기가 분모에 들어가지 않는 것이 IoU 와의 결정적 차이다.
    """
    area = polygon_area(polygon)
    if area <= 0.0:
        return 0.0
    return min(1.0, intersection_area(polygon, rect) / area)


def iou(polygon: Polygon, rect: Rect) -> float:
    """IoU(Intersection over Union) — 비교용으로만 남겨 둔다.

    4.3 (1)에서 IoA 를 택한 근거를 숫자로 보이기 위해 같이 계산한다.
    """
    inter = intersection_area(polygon, rect)
    union = polygon_area(polygon) + rect_area(rect) - inter
    if union <= 0.0:
        return 0.0
    return inter / union


def centroid(polygon: Polygon) -> Point:
    """다각형 무게중심. 주차면 번호를 그릴 위치를 잡는 데 쓴다."""
    area = polygon_area(polygon)
    if area <= 0.0:
        xs = [point[0] for point in polygon]
        ys = [point[1] for point in polygon]
        return (sum(xs) / len(xs), sum(ys) / len(ys))
    cx = cy = 0.0
    count = len(polygon)
    for index in range(count):
        x1, y1 = polygon[index]
        x2, y2 = polygon[(index + 1) % count]
        cross = x1 * y2 - x2 * y1
        cx += (x1 + x2) * cross
        cy += (y1 + y2) * cross
    signed = 0.0
    for index in range(count):
        x1, y1 = polygon[index]
        x2, y2 = polygon[(index + 1) % count]
        signed += x1 * y2 - x2 * y1
    signed /= 2.0
    return (cx / (6.0 * signed), cy / (6.0 * signed))
