"""시나리오 7 : 인식 파이프라인 회귀 확인.

2.3 절에서 측정한 성능이 코드를 고친 뒤에도 유지되는지 본다. 정확한 수치를
못 박으면 사소한 변경에도 깨지므로, '이 선 아래로 내려가면 안 된다'는
하한선만 건다.

하한선을 느슨하게 잡는 것이 중요하다. 수치를 측정값에 딱 맞춰 두면 난수
시드를 바꾸거나 OpenCV 판이 올라가는 것만으로 깨지고, 그러면 아무도 이
시나리오를 믿지 않게 된다.
"""

from __future__ import annotations

import json
import sys
from pathlib import Path

import cv2

from harness import Scenario

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "03_recognition"))

from detector import build_detector           # noqa: E402
from evaluate import evaluate, load_truth     # noqa: E402
from pipeline import RecognitionPipeline      # noqa: E402

# 하한선. 2.3 절의 측정값에서 여유를 두고 내려 잡았다.
MIN_RECALL = 0.80
MIN_EXACT = 0.50
MAX_MEAN_MS = 60.0


def main() -> int:
    scenario = Scenario("시나리오 7 — 인식 파이프라인 회귀")

    dataset = ROOT / "data" / "dataset"
    if not (dataset / "ground_truth.json").exists():
        scenario.check_true("데이터셋 존재", False,
                            "01_dataset/sample_maker.py 를 먼저 실행한다")
        return 0 if scenario.report() else 1

    records, image_dir = load_truth(dataset)
    scenario.check("데이터셋 장수", len(records), 120)

    pipeline = RecognitionPipeline(detector=build_detector(None, quiet=True))
    # 기본값이 측정으로 정한 조합인지 확인한다. 이 값이 뒤집히면 2.3 절의
    # 결론과 운영 설정이 어긋난 것이다.
    scenario.check_true("장면 보정은 꺼져 있다", pipeline.enhance_scene is False)
    scenario.check_true("조각 보정은 켜져 있다", pipeline.enhance_crop is True)

    stats = evaluate(pipeline, records, image_dir)

    total = sum(stat.total for stat in stats.values())
    detected = sum(stat.detected for stat in stats.values())
    exact = sum(stat.exact for stat in stats.values())
    elapsed = sum(stat.elapsed for stat in stats.values())

    recall = detected / total
    exact_rate = exact / total
    mean_ms = elapsed / total

    scenario.check_true("전체 재현율 하한", recall >= MIN_RECALL,
                        f"{recall:.3f} >= {MIN_RECALL}")
    scenario.check_true("전체 완전일치율 하한", exact_rate >= MIN_EXACT,
                        f"{exact_rate:.3f} >= {MIN_EXACT}")
    scenario.check_true("평균 추론 시간 상한", mean_ms <= MAX_MEAN_MS,
                        f"{mean_ms:.1f}ms <= {MAX_MEAN_MS}ms")

    # 조건별로도 바닥을 친 곳이 없는지 본다. 전체 평균만 보면 한 조건이
    # 완전히 망가져도 다른 조건이 가려 준다.
    for key, label in (("day", "주간"), ("night", "야간"),
                       ("backlight", "역광"), ("tilt", "기울어짐")):
        stat = stats.get(key)
        if stat is None:
            continue
        scenario.check_true(f"{label} 재현율 0.60 이상",
                            stat.recall >= 0.60,
                            f"재현율 {stat.recall:.3f} · "
                            f"완전일치 {stat.exact_rate:.3f}")

    # 측정값을 파일로 남긴다. 다음에 고쳤을 때 비교할 기준이 된다.
    report = {
        "recall": round(recall, 4),
        "exact_rate": round(exact_rate, 4),
        "mean_ms": round(mean_ms, 2),
        "by_condition": {
            key: {"recall": round(stat.recall, 4),
                  "precision": round(stat.precision, 4),
                  "exact_rate": round(stat.exact_rate, 4),
                  "mean_ms": round(stat.mean_ms, 2)}
            for key, stat in stats.items()
        },
    }
    out = ROOT / "data" / "eval_report.json"
    out.write_text(json.dumps(report, ensure_ascii=False, indent=1),
                   encoding="utf-8")
    scenario.note("측정 결과 저장", str(out.relative_to(ROOT)))

    return 0 if scenario.report() else 1


if __name__ == "__main__":
    raise SystemExit(main())
