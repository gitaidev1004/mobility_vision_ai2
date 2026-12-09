"""비전 AI 실습에 필요한 파이썬 실행 환경을 점검하는 스크립트.

이 스크립트는 외부 서비스에 접속하지 않고, 현재 가상환경에 설치된
라이브러리의 버전만 확인한다. 설치가 끝난 직후 가장 먼저 실행하여
'무엇이 설치되었고 무엇이 빠졌는지'를 한눈에 확인하는 용도이다.
"""

from __future__ import annotations

import platform
import sys
from importlib import import_module

# 점검 대상: (표시 이름, 임포트할 모듈 이름, 버전 속성 이름)
TARGETS: list[tuple[str, str, str]] = [
    ("NumPy", "numpy", "__version__"),
    ("OpenCV", "cv2", "__version__"),
    ("PyTorch", "torch", "__version__"),
    ("Ultralytics", "ultralytics", "__version__"),
    ("FastAPI", "fastapi", "__version__"),
    ("Pydantic", "pydantic", "VERSION"),
    ("Uvicorn", "uvicorn", "__version__"),
    ("Requests", "requests", "__version__"),
]


def resolve_version(module_name: str, attr: str) -> str:
    """모듈을 임포트하여 버전 문자열을 돌려준다. 실패하면 사유를 돌려준다."""
    try:
        module = import_module(module_name)
    except ImportError:
        return "미설치"
    except Exception as exc:  # 설치는 되었으나 로딩에 실패한 경우
        return f"로딩 실패({type(exc).__name__})"
    return str(getattr(module, attr, "버전 정보 없음"))


def main() -> int:
    print("=" * 62)
    print(" 비전 AI 실습 환경 점검")
    print("=" * 62)
    print(f"Python  : {sys.version.split()[0]}")
    print(f"실행 파일 : {sys.executable}")
    print(f"운영체제  : {platform.system()} {platform.release()}")
    print("-" * 62)

    missing: list[str] = []
    for label, module_name, attr in TARGETS:
        version = resolve_version(module_name, attr)
        if version == "미설치":
            missing.append(label)
        print(f"{label:<12}: {version}")

    print("-" * 62)
    if missing:
        print(f"설치가 필요한 라이브러리: {', '.join(missing)}")
        print("requirements.txt 를 다시 설치한 뒤 이 스크립트를 재실행한다.")
        return 1

    print("모든 라이브러리가 정상적으로 설치되었다.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
