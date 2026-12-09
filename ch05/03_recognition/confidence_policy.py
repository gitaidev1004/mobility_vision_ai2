"""탐지·인식 신뢰도에 따라 후속 처리를 결정하는 정책 모듈.

AI는 "맞다/틀리다"가 아니라 "얼마나 확신하는가"를 돌려준다. 업무
시스템은 그 확신도를 보고 (1) 자동 처리, (2) 관리자 확인, (3) 재촬영
요청 중 하나를 선택해야 한다. 이 판단 기준을 코드 한곳에 모아 두면
프로젝트마다 임계값만 바꿔서 재사용할 수 있다.
"""

from __future__ import annotations

from dataclasses import dataclass
from enum import Enum


class Decision(str, Enum):
    """인식 결과에 대한 처리 구분."""

    AUTO = "AUTO"          # 자동 처리(차단기 개방, 입차 등록 등)
    REVIEW = "REVIEW"      # 관리자 확인 필요
    RETAKE = "RETAKE"      # 재촬영 또는 수동 입력 요청


@dataclass(frozen=True)
class PolicyThresholds:
    """정책 임계값. 프로젝트별로 이 값만 조정한다."""

    detect_auto: float = 0.70      # 탐지 신뢰도 자동 처리 기준
    detect_min: float = 0.35       # 이 값 미만이면 탐지 실패로 본다
    ocr_auto: float = 0.80         # OCR 신뢰도 자동 처리 기준
    ocr_min: float = 0.45          # 이 값 미만이면 판독 불가로 본다


@dataclass(frozen=True)
class PolicyResult:
    """정책 판단 결과."""

    decision: Decision
    score: float            # 종합 점수(0.0 ~ 1.0)
    reason: str

    def as_dict(self) -> dict[str, object]:
        return {
            "decision": self.decision.value,
            "score": round(self.score, 4),
            "reason": self.reason,
        }


def combined_score(detect_conf: float, ocr_conf: float) -> float:
    """탐지와 인식 신뢰도를 하나의 점수로 합친다.

    두 값의 곱을 쓰면 한쪽이 낮을 때 전체 점수가 확실히 낮아지므로,
    '탐지는 잘했지만 글자를 못 읽은' 경우를 걸러 내기 좋다.
    """
    return max(0.0, min(1.0, detect_conf)) * max(0.0, min(1.0, ocr_conf))


def decide(detect_conf: float, ocr_conf: float, pattern_valid: bool,
           thresholds: PolicyThresholds | None = None) -> PolicyResult:
    """세 가지 입력으로 최종 처리 구분을 결정한다."""
    limits = thresholds or PolicyThresholds()
    score = combined_score(detect_conf, ocr_conf)

    if detect_conf < limits.detect_min:
        return PolicyResult(Decision.RETAKE, score,
                            f"번호판 탐지 신뢰도 부족({detect_conf:.2f})")
    if ocr_conf < limits.ocr_min:
        return PolicyResult(Decision.RETAKE, score,
                            f"문자 판독 신뢰도 부족({ocr_conf:.2f})")
    if not pattern_valid:
        return PolicyResult(Decision.REVIEW, score,
                            "차량번호 형식이 표준과 일치하지 않음")
    if detect_conf >= limits.detect_auto and ocr_conf >= limits.ocr_auto:
        return PolicyResult(Decision.AUTO, score, "자동 처리 기준 충족")

    return PolicyResult(Decision.REVIEW, score,
                        f"기준 미달(탐지 {detect_conf:.2f}, 인식 {ocr_conf:.2f})")


def describe(result: PolicyResult) -> str:
    """운영자 화면에 표시할 한글 안내 문구를 만든다."""
    messages = {
        Decision.AUTO: "자동 처리되었습니다.",
        Decision.REVIEW: "관리자 확인이 필요합니다.",
        Decision.RETAKE: "재촬영 또는 수동 입력이 필요합니다.",
    }
    return f"{messages[result.decision]} ({result.reason})"
