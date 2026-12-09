"""통합 시나리오 공통 도구.

이 교재의 통합 테스트는 psql 을 직접 부른다. 파이썬용 PostgreSQL 드라이버를
쓰지 않는 이유는, 그 드라이버가 깔려 있지 않은 실습 환경에서도 시나리오가
그대로 돌아가야 하기 때문이다. psql 은 PostgreSQL 을 설치하면 항상 함께
들어온다.

업무 API 를 거치지 않고 데이터베이스를 직접 확인하는 것이 중요하다. API 로만
검증하면 "API 가 돌려준 값이 API 가 저장한 값과 같다"는 동어반복이 된다.
실제로 테이블에 무엇이 남았는지를 봐야 제약과 트리거까지 함께 시험된다.
"""

from __future__ import annotations

import os
import subprocess
import sys
from dataclasses import dataclass, field

PSQL = ["psql", "-h", os.environ.get("PGHOST", "/tmp"),
        "-p", os.environ.get("PGPORT", "5444"),
        "-U", os.environ.get("PGUSER", "parking"),
        "-d", os.environ.get("PGDATABASE", "parking_db")]


class SqlError(RuntimeError):
    """psql 이 오류를 돌려줬다."""


def run_sql(sql: str, tolerate: bool = False) -> str:
    """SQL 을 실행하고 표준 출력을 돌려준다.

    `tolerate` 가 켜져 있으면 오류가 나도 예외를 던지지 않고 오류 메시지를
    돌려준다. 제약이 위반을 거부하는 것을 확인하는 시나리오에서 쓴다.
    """
    command = PSQL + ["-v", "ON_ERROR_STOP=1", "-t", "-A", "-F", "|", "-c", sql]
    result = subprocess.run(command, capture_output=True, text=True)
    if result.returncode != 0:
        if tolerate:
            return result.stderr.strip()
        raise SqlError(result.stderr.strip())
    return result.stdout.strip()


def query(sql: str) -> list[list[str]]:
    """SELECT 결과를 행 목록으로 돌려준다."""
    output = run_sql(sql)
    if not output:
        return []
    return [line.split("|") for line in output.splitlines()]


def scalar(sql: str) -> str:
    """값 하나를 돌려주는 질의."""
    rows = query(sql)
    return rows[0][0] if rows else ""


def expect_rejected(sql: str) -> str:
    """위반해야 하는 SQL 을 실행하고 거부 사유를 돌려준다."""
    message = run_sql(sql, tolerate=True)
    if not message.startswith("ERROR"):
        raise AssertionError(f"거부되어야 하는데 통과했다: {sql[:60]}")
    # 'ERROR:  ...' 한 줄만 추린다.
    for line in message.splitlines():
        if line.startswith("ERROR"):
            return line.replace("ERROR:  ", "")
    return message.splitlines()[0]


@dataclass
class Scenario:
    """시나리오 하나의 실행 결과를 모은다."""

    name: str
    steps: list[tuple[str, bool, str]] = field(default_factory=list)

    def check(self, label: str, actual, expected) -> bool:
        """값을 비교해 단계 결과를 기록한다."""
        ok = str(actual) == str(expected)
        note = f"기대 {expected} / 결과 {actual}"
        self.steps.append((label, ok, note))
        return ok

    def check_true(self, label: str, condition: bool, note: str = "") -> bool:
        self.steps.append((label, bool(condition), note))
        return bool(condition)

    def note(self, label: str, note: str) -> None:
        """비교 없이 기록만 남긴다."""
        self.steps.append((label, True, note))

    @property
    def passed(self) -> int:
        return sum(1 for _, ok, _ in self.steps if ok)

    @property
    def failed(self) -> int:
        return sum(1 for _, ok, _ in self.steps if not ok)

    def report(self) -> bool:
        """결과를 표로 출력하고 전부 통과했는지 돌려준다."""
        print(f"\n[{self.name}]")
        print("-" * 72)
        for index, (label, ok, note) in enumerate(self.steps, start=1):
            mark = "PASS" if ok else "FAIL"
            print(f" {index:>2}. {label:<42} {mark}  {note}")
        print("-" * 72)
        print(f" 총 {len(self.steps)}단계 중 성공 {self.passed}, 실패 {self.failed}")
        return self.failed == 0


def reset_fixture() -> None:
    """시나리오 전용 데이터를 지운다.

    기준 데이터(주차장, 요금 정책, 차량)는 남기고, 시나리오가 만든 세션과
    결제만 지운다. 매번 전체를 다시 적재하면 시나리오 하나가 수 초씩 걸린다.
    """
    run_sql("""
        DELETE FROM payment WHERE session_id IN (
            SELECT session_id FROM parking_session
            WHERE plate_number LIKE 'T%');
        DELETE FROM recognition_log WHERE camera_id LIKE 'TEST-%';
        DELETE FROM parking_session WHERE plate_number LIKE 'T%';
        DELETE FROM season_pass WHERE plate_number LIKE 'T%';
    """)


def finish(ok: bool) -> None:
    """시나리오 종료 코드를 정한다. CI 가 이 값을 본다."""
    sys.exit(0 if ok else 1)
