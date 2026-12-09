"""바닥 평면과 화면 좌표를 잇는 호모그래피 계산.

주차면 좌표를 사람이 손으로 네 점씩 찍으면 100면짜리 주차장에 400번을 찍어야
한다. 더 큰 문제는 카메라를 한 번 고쳐 달면 그 400점이 전부 쓸모없어진다는
점이다. 그래서 이 교재는 주차면을 **바닥 평면의 설계 치수**(몇 번째 칸, 폭
2.5 m, 깊이 5.0 m)로 정의하고, 바닥 평면에서 화면으로 가는 변환 하나만 보정
대상으로 둔다. 카메라를 옮기면 바닥의 기준점 네 개만 다시 찍어 변환을 새로
구하면 되고, 주차면 정의는 손대지 않는다(4.3 (11)).

변환은 3×3 호모그래피다. 미지수가 여덟 개이므로 대응점 네 쌍이면 선형
연립방정식으로 정확히 풀린다. 외부 라이브러리 없이 가우스 소거법으로 푼다.
"""

from __future__ import annotations

Point = tuple[float, float]


def solve(source: list[Point], target: list[Point]) -> list[float]:
    """대응점 네 쌍으로 호모그래피 계수 여덟 개를 구한다.

    u = (h0·x + h1·y + h2) / (h6·x + h7·y + 1)
    v = (h3·x + h4·y + h5) / (h6·x + h7·y + 1)

    분모를 양변에 곱해 정리하면 각 대응점이 식 두 개를 준다. 네 쌍이면
    8×8 연립방정식이 되고, 대응점이 한 직선 위에 있지 않으면 유일해가 있다.
    """
    if len(source) != 4 or len(target) != 4:
        raise ValueError("대응점은 정확히 네 쌍이어야 한다")

    rows: list[list[float]] = []
    for (x, y), (u, v) in zip(source, target):
        rows.append([x, y, 1, 0, 0, 0, -x * u, -y * u, u])
        rows.append([0, 0, 0, x, y, 1, -x * v, -y * v, v])
    return _gauss(rows)


def _gauss(rows: list[list[float]]) -> list[float]:
    """부분 피보팅을 쓰는 가우스 소거법.

    피보팅 없이 풀면 첫 대응점의 x 가 0 일 때 0 으로 나누게 된다. 기준점을
    주차장 모서리에 잡는 일이 흔하므로 실제로 걸리는 함정이다.
    """
    size = len(rows)
    for column in range(size):
        pivot = max(range(column, size), key=lambda r: abs(rows[r][column]))
        if abs(rows[pivot][column]) < 1e-12:
            raise ValueError("기준점 네 개가 한 직선 위에 있어 변환을 구할 수 없다")
        rows[column], rows[pivot] = rows[pivot], rows[column]
        scale = rows[column][column]
        rows[column] = [value / scale for value in rows[column]]
        for other in range(size):
            if other == column:
                continue
            factor = rows[other][column]
            if factor == 0.0:
                continue
            rows[other] = [a - factor * b
                           for a, b in zip(rows[other], rows[column])]
    return [row[size] for row in rows]


def project(coefficients: list[float], point: Point) -> Point:
    """바닥 좌표 한 점을 화면 좌표로 옮긴다."""
    h0, h1, h2, h3, h4, h5, h6, h7 = coefficients
    x, y = point
    denominator = h6 * x + h7 * y + 1.0
    if abs(denominator) < 1e-12:
        raise ValueError(f"소실선 위의 점은 화면에 맺히지 않는다: {point}")
    return ((h0 * x + h1 * y + h2) / denominator,
            (h3 * x + h4 * y + h5) / denominator)


def project_polygon(coefficients: list[float],
                    polygon: list[Point]) -> list[Point]:
    """바닥 평면의 다각형을 화면 다각형으로 옮긴다.

    호모그래피는 직선을 직선으로 보내므로 바닥의 직사각형 주차면은 화면에서
    사다리꼴이 된다. 네 점만 변환하면 변의 모양은 자동으로 맞는다.
    """
    return [project(coefficients, point) for point in polygon]


def reprojection_error(coefficients: list[float], source: list[Point],
                       target: list[Point]) -> float:
    """구한 변환이 기준점을 얼마나 정확히 되돌리는지 센다.

    기준점 네 개로 푼 변환은 그 네 점에서는 오차가 0 에 가깝다. 그래서
    보정 품질은 기준점이 아닌 **검증점**으로 재야 한다. 이 함수는 어느 쪽
    점 묶음이든 받아 평균 픽셀 오차를 돌려준다.
    """
    if not source:
        return 0.0
    total = 0.0
    for ground, expected in zip(source, target):
        u, v = project(coefficients, ground)
        total += ((u - expected[0]) ** 2 + (v - expected[1]) ** 2) ** 0.5
    return total / len(source)
