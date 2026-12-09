"""서버의 vision 패키지가 03_recognition 과 어긋나지 않았는지 확인한다.

같은 모듈을 두 곳에 복사해 두면 한쪽만 고치는 사고가 반드시 생긴다. 평가
스크립트에서 고친 임계값이 서버에 반영되지 않으면, 측정에서 잘 나온 설정이
운영에서 재현되지 않는다. 그런 일이 생기면 원인을 찾기까지 한참 걸린다.

복사본의 내용을 통째로 비교하지는 않는다. 서버 패키지는 상대 임포트를 쓰므로
import 줄이 다를 수밖에 없다. import 줄을 뺀 나머지만 비교한다.
"""

from __future__ import annotations

import re
from pathlib import Path

import pytest

SERVER_VISION = Path(__file__).resolve().parents[1] / "app" / "vision"
STANDALONE = Path(__file__).resolve().parents[2] / "03_recognition"

MODULES = ["plate_rules", "confidence_policy", "detector", "cropper",
           "preprocess", "ocr_plate", "pipeline"]


def _body(path: Path) -> str:
    """import 줄과 빈 줄을 빼고 본문만 남긴다."""
    lines = []
    for line in path.read_text(encoding="utf-8").splitlines():
        stripped = line.strip()
        if not stripped:
            continue
        if re.match(r"^(from|import)\s", stripped):
            continue
        lines.append(line.rstrip())
    return "\n".join(lines)


@pytest.mark.parametrize("name", MODULES)
def test_vision_module_matches_standalone(name):
    server = SERVER_VISION / f"{name}.py"
    standalone = STANDALONE / f"{name}.py"
    assert server.exists(), f"서버 쪽 {name}.py 가 없다"
    assert standalone.exists(), f"단독 실행용 {name}.py 가 없다"
    assert _body(server) == _body(standalone), (
        f"{name}.py 의 본문이 서로 다르다. "
        f"03_recognition 에서 고친 내용을 app/vision 에도 반영해야 한다."
    )
