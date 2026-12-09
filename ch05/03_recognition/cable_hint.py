"""충전 케이블 연결 여부의 영상 보조 지표.

이 모듈의 결론을 먼저 적는다. **영상만으로 케이블 연결을 확정하면 안
된다.** 이 모듈이 돌려주는 값은 보조 지표이고, 최종 판단은 충전기 API
의 전류값이 한다.

그렇게 정한 근거는 추측이 아니라 측정이다. `evaluate.py` 를 돌리면
조건별 정확도가 나온다. 주간에는 쓸 만하지만 야간과 비에서 급격히
떨어지고, 무엇보다 **틀리는 방향이 한쪽으로 치우치지 않는다**. 연결된
것을 못 보기도 하고, 차 밑 그림자를 케이블로 보기도 한다. 둘 중 하나만
틀린다면 임계를 옮겨 보정할 수 있지만, 양쪽으로 틀리면 보정이 안 된다.

그러면 왜 만드는가. 두 가지 쓸모가 있다.

1. 충전기 API 가 끊긴 동안 관리자 화면에 "케이블은 꽂혀 보입니다"
   한 줄을 띄울 수 있다. 판정이 아니라 참고 정보다.
2. 충전기는 CHARGING 인데 영상에는 케이블이 안 보이면, 둘 중 하나가
   틀린 것이다. 이 불일치 자체가 점검 신호가 된다.

판정에 쓰지 않을 값을 굳이 기록하는 이유가 여기에 있다. 두 출처가
어긋나는 순간을 잡아내려면 양쪽을 다 가지고 있어야 한다.
"""

from __future__ import annotations

from dataclasses import dataclass
from enum import Enum

import cv2
import numpy as np


class CableHint(str, Enum):
    """영상으로 본 케이블 연결 추정."""

    LINKED = "LINKED"      # 선형 구조가 뚜렷하다
    UNLINKED = "UNLINKED"  # 선형 구조가 없다
    UNSURE = "UNSURE"      # 둘 사이. 판단을 보류한다.


@dataclass(frozen=True)
class CableEvidence:
    """추정값과 그 근거."""

    hint: CableHint
    score: float            # 0.0 ~ 1.0
    segment_count: int      # 검출된 선분 수
    longest: float          # 가장 긴 선분 길이(픽셀)
    reason: str

    def agrees_with(self, charger_state: str) -> bool:
        """충전기 보고와 영상 추정이 맞아떨어지는지.

        UNSURE 는 어느 쪽과도 어긋나지 않는다고 본다. 모른다는 값을
        불일치로 세면 점검 신호가 거짓으로 가득 찬다.
        """
        if self.hint is CableHint.UNSURE:
            return True
        plugged = charger_state in ("PREPARING", "CHARGING", "FINISHING")
        return (self.hint is CableHint.LINKED) == plugged


class CableHintDetector:
    """기둥과 차량 사이 영역에서 선형 구조를 찾는다.

    탐색 범위를 기둥과 차량 사이로 좁히는 것이 핵심이다. 장면 전체에
    허프 변환을 걸면 주차 구획선이 전부 잡혀 아무 값도 못 쓴다. 범위를
    좁혀도 차체 아래 그림자는 여전히 들어온다.
    """

    def __init__(self, min_length: int = 34, link_score: float = 0.55,
                 unlink_score: float = 0.28) -> None:
        self.min_length = min_length
        self.link_score = link_score
        self.unlink_score = unlink_score

    def detect(self, image: np.ndarray, hook: tuple[int, int],
               port: tuple[int, int]) -> CableEvidence:
        """거치대 좌표와 충전구 좌표 사이를 살핀다."""
        roi, offset = self._roi(image, hook, port)
        if roi.size == 0:
            return CableEvidence(CableHint.UNSURE, 0.0, 0, 0.0,
                                 "탐색 영역이 비었다")

        gray = cv2.cvtColor(roi, cv2.COLOR_BGR2GRAY)
        gray = cv2.bilateralFilter(gray, 7, 45, 45)
        edges = cv2.Canny(gray, 40, 120)

        segments = cv2.HoughLinesP(edges, 1, np.pi / 180, threshold=26,
                                   minLineLength=self.min_length,
                                   maxLineGap=9)
        if segments is None:
            return CableEvidence(CableHint.UNLINKED, 0.0, 0, 0.0,
                                 "선형 구조 없음")

        # HoughLinesP 의 반환 모양은 OpenCV 판에 따라 (N, 1, 4) 이기도 하고
        # (N, 4) 이기도 하다. 한쪽만 가정하면 판을 올렸을 때 터진다.
        lines = segments.reshape(-1, 4)

        span = max(1.0, float(np.hypot(port[0] - hook[0], port[1] - hook[1])))
        best = 0.0
        total = 0.0
        kept = 0
        for line in lines:
            x1, y1, x2, y2 = line
            length = float(np.hypot(x2 - x1, y2 - y1))
            if length < self.min_length:
                continue
            # 완전한 수평·수직 선분은 주차선이나 차체 모서리일 확률이 높다.
            angle = abs(np.degrees(np.arctan2(y2 - y1, x2 - x1)))
            angle = min(angle, 180.0 - angle)
            if angle < 3.0 or angle > 86.0:
                continue
            kept += 1
            total += length
            best = max(best, length)

        # 가장 긴 선분 하나로 점수를 매기면 안 된다. 늘어진 케이블은
        # 곡선이라 허프 변환이 짧은 선분 여러 개로 쪼개 돌려준다. 처음
        # 최장 선분만 썼을 때 연결된 68장 중 7장만 잡혔다. 받아들인
        # 선분의 길이를 모두 더해 직선 거리와 견주는 쪽이 맞다.
        score = min(1.0, total / span) if kept else 0.0
        if score >= self.link_score:
            hint, reason = CableHint.LINKED, f"선분 {best:.0f}px / 간격 {span:.0f}px"
        elif score <= self.unlink_score:
            hint, reason = CableHint.UNLINKED, f"최장 선분 {best:.0f}px 로 짧다"
        else:
            hint, reason = CableHint.UNSURE, f"점수 {score:.2f} 가 경계 구간이다"
        return CableEvidence(hint, round(score, 3), kept, round(best, 1), reason)

    def _roi(self, image: np.ndarray, hook: tuple[int, int],
             port: tuple[int, int]) -> tuple[np.ndarray, tuple[int, int]]:
        """두 점을 감싸는 사각형을 여유 있게 잘라낸다."""
        h, w = image.shape[:2]
        pad = 26
        x1 = max(0, min(hook[0], port[0]) - pad)
        x2 = min(w, max(hook[0], port[0]) + pad)
        y1 = max(0, min(hook[1], port[1]) - pad)
        # 케이블은 아래로 늘어지므로 아래쪽을 넉넉히 잡는다.
        y2 = min(h, max(hook[1], port[1]) + pad * 3)
        return image[y1:y2, x1:x2], (x1, y1)
