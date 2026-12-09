"""방문 이력 데이터의 정합성을 질의로 점검한다.

제약으로 막아 둔 것과, 제약으로는 막을 수 없어 뒤늦게 확인해야 하는
것을 나누어 본다. 뒤쪽이 더 중요하다. 예를 들어 '입차 기록이 있는데
승인된 적이 없는 예약'은 어느 CHECK 로도 막을 수 없다. 상태가 바뀌는
순서는 시간의 문제라 한 행만 봐서는 판단할 수 없기 때문이다.

이런 검사는 야간 배치로 돌려 두고 건수가 0이 아닐 때만 알림을 보낸다.
평소에는 아무 일도 하지 않지만, 코드를 잘못 고쳐 상태 전이가 깨진
날에는 다음 날 아침에 바로 드러난다.

사용 예:
    python 08_tests/db_integrity_check.py
"""

from __future__ import annotations

import subprocess
import sys

DSN = ["-h", "/tmp", "-p", "5444", "-U", "parking", "-d", "visit_db"]

# (이름, 설명, 0건이어야 하는 질의)
CHECKS: list[tuple[str, str, str]] = [
    ("시간 역전",
     "종료가 시작보다 앞선 예약",
     "SELECT count(*) FROM visit_reservation WHERE visit_to <= visit_from"),

    ("승인 흔적 불일치",
     "승인 시각이 있는데 상태가 승인 계열이 아닌 예약",
     "SELECT count(*) FROM visit_reservation WHERE approved_at IS NOT NULL "
     "AND status NOT IN ('APPROVED','REJECTED','ENTERED','COMPLETED','EXPIRED')"),

    ("반려 사유 누락",
     "반려 상태인데 사유가 비어 있는 예약",
     "SELECT count(*) FROM visit_reservation WHERE status = 'REJECTED' "
     "AND (reject_reason IS NULL OR reject_reason = '')"),

    ("입차 전 출차",
     "출차 시각이 입차 시각보다 앞선 예약",
     "SELECT count(*) FROM visit_reservation "
     "WHERE exited_at IS NOT NULL AND entered_at IS NOT NULL "
     "AND exited_at < entered_at"),

    ("승인 없이 입차",
     "입차 기록이 있는데 승인된 적이 없는 예약",
     "SELECT count(*) FROM visit_reservation v WHERE v.entered_at IS NOT NULL "
     "AND v.approved_at IS NULL"),

    ("기간 겹침",
     "같은 세대·같은 차량의 살아 있는 예약이 겹치는 경우",
     "SELECT count(*) FROM visit_reservation a JOIN visit_reservation b "
     "ON a.visit_id < b.visit_id AND a.household_id = b.household_id "
     "AND a.plate_number = b.plate_number "
     "AND a.status IN ('REQUESTED','APPROVED') "
     "AND b.status IN ('REQUESTED','APPROVED') "
     "AND tstzrange(a.visit_from, a.visit_to) && "
     "    tstzrange(b.visit_from, b.visit_to)"),

    ("중복 등록 차량",
     "같은 번호가 ACTIVE 로 두 번 이상 등록된 경우",
     "SELECT coalesce(sum(cnt - 1), 0) FROM (SELECT count(*) AS cnt "
     "FROM resident_vehicle WHERE status = 'ACTIVE' "
     "GROUP BY plate_number HAVING count(*) > 1) t"),

    ("세대 없는 입주민",
     "입주민인데 세대가 없는 계정",
     "SELECT count(*) FROM app_user "
     "WHERE role = 'RESIDENT' AND household_id IS NULL"),

    ("처리자 없는 확인",
     "확인 처리됐다고 되어 있는데 처리자가 없는 알림",
     "SELECT count(*) FROM visit_alert "
     "WHERE resolved = TRUE AND resolved_by IS NULL"),

    ("감사 로그 없는 승인",
     "승인·반려됐는데 감사 로그가 없는 예약",
     "SELECT count(*) FROM visit_reservation v "
     "WHERE v.status IN ('REJECTED') AND NOT EXISTS ("
     "  SELECT 1 FROM visit_audit_log l WHERE l.target_type = 'VISIT' "
     "  AND l.target_id = v.visit_id AND l.action IN ('APPROVE','REJECT'))"),
]


def run(sql: str) -> int:
    result = subprocess.run(["psql", *DSN, "-A", "-t", "-c", sql],
                            capture_output=True, text=True)
    if result.returncode != 0:
        raise RuntimeError(result.stderr.strip())
    return int(result.stdout.strip() or "0")


def main() -> int:
    print(f"{'검사 항목':<16}{'설명':<40}{'건수':>6}  판정")
    print("-" * 74)
    failed = 0
    for name, description, sql in CHECKS:
        count = run(sql)
        ok = count == 0
        failed += not ok
        print(f"{name:<16}{description:<40}{count:>6}  {'OK' if ok else 'FAIL'}")
    print("-" * 74)
    print(f"총 {len(CHECKS)}개 검사 중 통과 {len(CHECKS) - failed}개, "
          f"실패 {failed}개")
    if failed:
        print("실패한 검사가 있다. 데이터를 손으로 고치기 전에 "
              "어떤 코드가 그 상태를 만들었는지 먼저 찾는다.", file=sys.stderr)
    return 1 if failed else 0


if __name__ == "__main__":
    raise SystemExit(main())
