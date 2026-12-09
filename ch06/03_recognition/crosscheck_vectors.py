"""자바 판정기와 파이썬 판정기의 교차 검증.

자바 쪽 하네스가 떨어뜨린 벡터 파일을 읽어, 같은 입력에 같은 판정이 나오는지
확인한다. 두 구현이 갈라지는 순간 화면과 서버가 다른 말을 하게 되므로, 이
검사는 빌드 때마다 돌려야 한다.

사용 예:
    python 03_recognition/crosscheck_vectors.py vectors/match_vectors.tsv
"""

from __future__ import annotations

import sys
from pathlib import Path

from plate_match import judge

HEADER = ("reserved", "raw", "detect", "ocr", "verdict", "distance", "note")


def load(path: Path) -> list[dict[str, str]]:
    rows: list[dict[str, str]] = []
    with path.open(encoding="utf-8") as handle:
        header = handle.readline().rstrip("\n").split("\t")
        if tuple(header) != HEADER:
            raise ValueError(f"벡터 파일 머리글이 다르다: {header}")
        for line in handle:
            if not line.strip():
                continue
            values = line.rstrip("\n").split("\t")
            rows.append(dict(zip(header, values)))
    return rows


def main() -> int:
    path = Path(sys.argv[1] if len(sys.argv) > 1 else "vectors/match_vectors.tsv")
    if not path.exists():
        print(f"벡터 파일이 없다: {path}")
        print("먼저 자바 하네스를 --vectors 옵션으로 실행한다.")
        return 2

    rows = load(path)
    mismatched = 0
    for index, row in enumerate(rows, start=1):
        raw = None if row["raw"] == "<null>" else row["raw"]
        result = judge(row["reserved"], raw, float(row["detect"]), float(row["ocr"]))
        same_verdict = result.verdict.value == row["verdict"]
        same_distance = result.edit_distance == int(row["distance"])
        if same_verdict and same_distance:
            continue
        mismatched += 1
        print(f"[{index:2d}] {row['note']}")
        print(f"     입력 예약={row['reserved']} 인식={row['raw']} "
              f"탐지={row['detect']} 인식신뢰도={row['ocr']}")
        print(f"     자바 {row['verdict']}(거리 {row['distance']}) ≠ "
              f"파이썬 {result.verdict.value}(거리 {result.edit_distance})")
        print(f"     파이썬 사유: {result.reason}")

    print(f"벡터 {len(rows)}건 비교: 일치 {len(rows) - mismatched}건, "
          f"불일치 {mismatched}건")
    return 0 if mismatched == 0 else 1


if __name__ == "__main__":
    raise SystemExit(main())
