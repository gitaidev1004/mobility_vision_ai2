"""인식 결과 이미지와 추론 로그를 남기는 모듈.

운영에 들어가면 "그때 그 차량이 왜 저 번호로 들어갔는가"를 설명해야 하는 일이
반드시 생긴다. 정산 금액을 놓고 다툼이 생기면 더욱 그렇다. 그래서 인식 결과는
두 벌로 남긴다.

- 확인용 이미지 : 원본 위에 탐지 사각형과 읽은 번호를 그린 JPG
- 추론 로그     : 좌표, 두 신뢰도, 판정, 소요 시간을 담은 JSON 한 줄

로그를 JSON Lines 로 두는 이유는, 하루치 파일을 그대로 이어 붙여도 깨지지 않고
한 줄씩 읽어 처리할 수 있기 때문이다. 이미지 파일 이름과 로그의 image_path 가
같은 값을 가리키므로, 로그에서 사건을 찾아 이미지를 바로 열 수 있다.
"""

from __future__ import annotations

import json
from datetime import datetime
from pathlib import Path

import cv2
import numpy as np

from pipeline import PipelineResult


def result_image(image: np.ndarray, result: PipelineResult) -> np.ndarray:
    """원본 위에 탐지 결과를 그려 확인용 이미지를 만든다.

    판정에 따라 색을 달리한다. 자동 처리는 초록, 관리자 확인은 주황, 재촬영은
    빨강이다. 관리자가 목록에서 섬네일만 훑어도 손봐야 할 건이 눈에 띈다.
    """
    colors = {"AUTO": (0, 200, 80), "REVIEW": (0, 165, 255),
              "RETAKE": (40, 40, 220)}
    canvas = image.copy()
    for plate in result.plates:
        color = colors.get(plate.decision.value, (200, 200, 200))
        x1, y1, x2, y2 = plate.box
        cv2.rectangle(canvas, (x1, y1), (x2, y2), color, 2)
        caption = f"{plate.plate_number or '?'} {plate.score:.2f}"
        text_y = y1 - 8 if y1 > 24 else y2 + 20
        cv2.putText(canvas, caption, (x1, text_y), cv2.FONT_HERSHEY_SIMPLEX,
                    0.55, color, 2, cv2.LINE_AA)
    return canvas


def save_result(image: np.ndarray, result: PipelineResult,
                storage: Path, camera_id: str = "CAM-01",
                event_type: str = "ENTRY") -> dict[str, object]:
    """확인용 이미지와 로그 한 줄을 저장하고 로그 내용을 돌려준다.

    날짜별 하위 디렉터리로 나눠 저장한다. 한 디렉터리에 파일이 수십만 개
    쌓이면 목록을 읽는 것만으로도 느려지기 때문이다.
    """
    now = datetime.now()
    day_dir = storage / now.strftime("%Y%m%d")
    day_dir.mkdir(parents=True, exist_ok=True)

    stem = f"{now.strftime('%H%M%S_%f')[:-3]}_{camera_id}_{event_type}"
    image_path = day_dir / f"{stem}.jpg"
    cv2.imwrite(str(image_path), result_image(image, result),
                [cv2.IMWRITE_JPEG_QUALITY, 85])

    record = {
        "recognized_at": now.isoformat(timespec="milliseconds"),
        "camera_id": camera_id,
        "event_type": event_type,
        "image_path": str(image_path),
        **result.as_dict(),
    }
    with (day_dir / "inference.jsonl").open("a", encoding="utf-8") as handle:
        handle.write(json.dumps(record, ensure_ascii=False) + "\n")
    return record


def read_log(path: Path) -> list[dict]:
    """JSON Lines 로그를 읽어 목록으로 돌려준다."""
    if not path.exists():
        return []
    rows = []
    for line in path.read_text(encoding="utf-8").splitlines():
        if line.strip():
            rows.append(json.loads(line))
    return rows


def summarize(rows: list[dict]) -> dict[str, object]:
    """로그를 요약한다. 운영 화면의 일일 통계에 쓴다."""
    if not rows:
        return {"count": 0}
    decisions: dict[str, int] = {}
    elapsed = 0.0
    for row in rows:
        decisions[row["decision"]] = decisions.get(row["decision"], 0) + 1
        elapsed += float(row.get("elapsed_ms", 0.0))
    return {
        "count": len(rows),
        "decisions": decisions,
        "auto_rate": round(decisions.get("AUTO", 0) / len(rows), 4),
        "mean_elapsed_ms": round(elapsed / len(rows), 2),
    }
