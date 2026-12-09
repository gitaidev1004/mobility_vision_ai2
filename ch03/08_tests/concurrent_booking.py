"""같은 차량으로 동시에 들어온 예약 두 건이 어떻게 되는지 직접 확인한다.

애플리케이션의 중복 검사만으로는 막을 수 없는 틈이 있다. 두 요청이
거의 같은 순간에 들어오면 둘 다 '겹치는 예약 없음'을 보고 통과한 뒤
둘 다 INSERT 를 날린다. 그 틈이 실제로 존재하는지, 그리고 DB 의 배타
제약이 그것을 막아 주는지를 psql 두 개를 동시에 열어 확인한다.

흐름은 이렇다.

  세션 A: BEGIN -> INSERT -> (커밋하지 않고 대기)
  세션 B: BEGIN -> INSERT -> 잠금 대기
  세션 A: COMMIT
  세션 B: 배타 제약 위반으로 거부

세션 B 가 '거부'가 아니라 '성공'으로 끝나면 제약이 제구실을 못 하는
것이므로 이 스크립트는 실패로 끝난다.

사용 예:
    python 08_tests/concurrent_booking.py
"""

from __future__ import annotations

import argparse
import subprocess
import sys
import time

DSN = ["-h", "/tmp", "-p", "5444", "-U", "parking", "-d", "visit_db"]

PLATE = "77모7777"
HOUSEHOLD = 1
REQUESTER = 1


def psql(sql: str) -> subprocess.CompletedProcess:
    return subprocess.run(["psql", *DSN, "-v", "ON_ERROR_STOP=1", "-c", sql],
                          capture_output=True, text=True)


def open_session() -> subprocess.Popen:
    """커밋을 미룰 수 있도록 psql 을 대화형으로 띄운다."""
    return subprocess.Popen(["psql", *DSN, "-q", "-A", "-t"],
                            stdin=subprocess.PIPE, stdout=subprocess.PIPE,
                            stderr=subprocess.STDOUT, text=True, bufsize=1)


def insert_sql() -> str:
    return (f"INSERT INTO visit_reservation (household_id, requested_by, "
            f"plate_number, visit_from, visit_to, status) VALUES "
            f"({HOUSEHOLD}, {REQUESTER}, '{PLATE}', "
            f"now() + interval '20 hours', now() + interval '23 hours', "
            f"'REQUESTED');")


def main() -> int:
    parser = argparse.ArgumentParser(description="동시 예약 충돌 확인")
    parser.add_argument("--wait", type=float, default=1.0,
                        help="세션 B 가 잠금에 걸릴 때까지 기다리는 초")
    args = parser.parse_args()

    psql(f"DELETE FROM visit_reservation WHERE plate_number = '{PLATE}';")

    print("세션 A: BEGIN 후 INSERT (커밋하지 않는다)")
    session_a = open_session()
    session_a.stdin.write("BEGIN;\n" + insert_sql() + "\n")
    session_a.stdin.flush()
    time.sleep(args.wait)

    print("세션 B: 같은 세대·같은 차량·겹치는 시간으로 INSERT")
    session_b = open_session()
    session_b.stdin.write("BEGIN;\n" + insert_sql() + "\n")
    session_b.stdin.flush()
    time.sleep(args.wait)
    print("  -> 세션 B 는 세션 A 가 끝날 때까지 잠금 대기 상태가 된다")

    print("세션 A: COMMIT")
    session_a.stdin.write("COMMIT;\n\\q\n")
    session_a.stdin.flush()
    out_a = session_a.communicate(timeout=20)[0]

    session_b.stdin.write("COMMIT;\n\\q\n")
    session_b.stdin.flush()
    out_b = session_b.communicate(timeout=20)[0]

    print()
    print("세션 A 출력:")
    for line in out_a.strip().splitlines():
        print(f"  {line}")
    print("세션 B 출력:")
    for line in out_b.strip().splitlines():
        print(f"  {line}")

    rows = psql(f"SELECT count(*) FROM visit_reservation "
                f"WHERE plate_number = '{PLATE}';").stdout
    count = int([line for line in rows.splitlines() if line.strip().isdigit()][0])

    print()
    print(f"최종 저장된 예약 수: {count}건")
    psql(f"DELETE FROM visit_reservation WHERE plate_number = '{PLATE}';")

    if count == 1 and "ex_visit_overlap" in out_b:
        print("판정: PASS — 동시 요청 중 한 건만 남고 나머지는 배타 제약이 거부했다")
        return 0
    print("판정: FAIL — 배타 제약이 동시 요청을 막지 못했다", file=sys.stderr)
    return 1


if __name__ == "__main__":
    raise SystemExit(main())
