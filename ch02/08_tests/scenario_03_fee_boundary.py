"""시나리오 3 : 요금 계산 경계값.

요금 계산기는 순수 자바로 떼어 두었으므로, 이 시나리오는 그 하네스를 그대로
불러 결과를 받는다. 파이썬에서 금액 계산을 다시 구현하지 않는 것이 핵심이다.
두 벌로 구현하면 어느 쪽이 맞는지 알 수 없고, 둘 다 틀릴 수도 있다.

실행 전에 javac 로 한 번 컴파일한다. 요금 규칙을 고친 뒤 컴파일을 잊고
돌리면, 예전 class 파일로 시험해 놓고 통과했다고 착각하게 된다.
"""

from __future__ import annotations

import re
import subprocess
from pathlib import Path

from harness import Scenario

BACKEND = Path(__file__).resolve().parents[1] / "05_backend"
BUILD = BACKEND / "build" / "selfcheck"


FEE_DIR = BACKEND / "src/main/java/com/visionai/parking/domain/parking/fee"

# 프레임워크 의존을 판별하는 표식. 이 중 하나라도 임포트하면 JDK 만으로는
# 컴파일할 수 없다.
FRAMEWORK_MARKS = ("org.springframework", "jakarta.persistence",
                   "org.hibernate", "jakarta.validation")

# 순수해야 하는 계산기 핵심 파일. 여기에 프레임워크가 스며들면 시나리오가
# 깨지도록 이름을 못 박아 둔다.
CORE_FILES = ["FeePolicy.java", "DiscountKind.java", "AppliedDiscount.java",
              "FeeBreakdown.java", "ParkingFeeCalculator.java"]


def is_pure(path: Path) -> bool:
    """그 파일이 프레임워크 없이 컴파일되는지 임포트 줄로 판단한다."""
    text = path.read_text(encoding="utf-8")
    return not any(mark in text for mark in FRAMEWORK_MARKS)


def pure_sources() -> list[Path]:
    """fee 패키지에서 프레임워크 의존이 없는 파일만 고른다."""
    return sorted(path for path in FEE_DIR.glob("*.java") if is_pure(path))


def compile_calculator() -> tuple[bool, str]:
    """요금 계산기와 하네스를 컴파일한다.

    패키지 전체가 아니라 순수한 파일만 골라 컴파일한다. 같은 패키지에
    JPA 엔티티와 스프링 서비스가 함께 있어도, 계산기 쪽이 그것들을 전혀
    참조하지 않으므로 따로 컴파일된다. 이 컴파일이 성공한다는 사실 자체가
    '계산 규칙이 프레임워크에서 분리돼 있다'는 증거다.
    """
    sources = pure_sources()
    command = ["javac", "-encoding", "UTF-8", "-d", str(BUILD)] + \
              [str(path) for path in sources] + \
              [str(BACKEND / "tools" / "FeeSelfCheck.java")]
    result = subprocess.run(command, capture_output=True, text=True)
    # javac 의 stderr 에는 JVM 이 붙이는 안내 줄이 섞일 수 있으므로,
    # 성공 여부는 종료 코드로만 판단하고 오류 메시지에서는 그 줄을 걷어낸다.
    noise = [line for line in result.stderr.splitlines()
             if line and not line.startswith("Picked up")]
    return result.returncode == 0, "\n".join(noise)


def run_selfcheck() -> tuple[int, str]:
    """하네스를 실행하고 (종료 코드, 출력) 을 돌려준다."""
    result = subprocess.run(
        ["java", "-Dstdout.encoding=UTF-8", "-cp", str(BUILD), "FeeSelfCheck"],
        capture_output=True, text=True)
    return result.returncode, result.stdout


def main() -> int:
    scenario = Scenario("시나리오 3 — 요금 계산 경계값")

    # 계산기 핵심 파일이 프레임워크를 끌어들이지 않았는지 먼저 확인한다.
    for name in CORE_FILES:
        scenario.check_true(f"프레임워크 비의존 — {name}", is_pure(FEE_DIR / name))

    sources = pure_sources()
    scenario.note("JDK 만으로 컴파일되는 파일", f"{len(sources)}개")

    ok, error = compile_calculator()
    scenario.check_true("요금 계산기 컴파일", ok, error[:50] or "오류 없음")
    if not ok:
        return 0 if scenario.report() else 1

    code, output = run_selfcheck()
    scenario.check("하네스 종료 코드", code, 0)

    # 출력에서 '총 N건 중 성공 M건, 실패 K건' 을 뽑아 확인한다.
    summary = re.search(r"총 (\d+)건 중 성공 (\d+)건, 실패 (\d+)건", output)
    scenario.check_true("결과 요약 줄을 찾았다", summary is not None)
    if summary:
        total, passed, failed = (int(value) for value in summary.groups())
        scenario.check("경계값 실패 건수", failed, 0)
        scenario.check("경계값 성공 건수", passed, total)
        scenario.note("검사한 경계값", f"{total}건")

    # 교재에서 설명한 핵심 경계값 세 개가 출력에 들어 있는지 확인한다.
    # 이 줄들이 사라졌다면 하네스에서 경계값이 빠진 것이다.
    for label in ("기본시간 1초 초과", "일상한 도달 411분", "10원 절사 (50분 7%)"):
        scenario.check_true(f"경계값 수록 — {label}", label in output)

    # 하루별 금액이 상한에 걸리는지 확인한다.
    scenario.check_true("49시간 주차의 하루별 금액",
                        "[20000, 20000, 2000]" in output,
                        "일 상한이 하루마다 따로 적용된다")

    failures = [line for line in output.splitlines() if "FAIL" in line]
    scenario.check("FAIL 줄 수", len(failures), 0)

    return 0 if scenario.report() else 1


if __name__ == "__main__":
    raise SystemExit(main())
