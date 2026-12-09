"""PyTorch 설치 상태와 CPU·GPU 실행 환경을 확인하는 스크립트.

번호판 인식 모델은 CPU만으로도 학습과 추론이 가능하지만, GPU가 있으면
학습 시간이 크게 줄어든다. 따라서 실습을 시작하기 전에 현재 장비가
어떤 연산 장치를 사용할 수 있는지 확인해 두어야 한다.
"""

from __future__ import annotations

import time

import torch


def pick_device() -> torch.device:
    """사용 가능한 가장 빠른 연산 장치를 선택한다."""
    if torch.cuda.is_available():
        return torch.device("cuda")
    # 애플 실리콘(M 시리즈)에서는 mps 백엔드를 사용할 수 있다.
    if getattr(torch.backends, "mps", None) and torch.backends.mps.is_available():
        return torch.device("mps")
    return torch.device("cpu")


def benchmark(device: torch.device, size: int = 512, repeat: int = 5) -> float:
    """정사각 행렬 곱을 반복 수행하여 1회 평균 소요 시간(ms)을 구한다."""
    left = torch.randn(size, size, device=device)
    right = torch.randn(size, size, device=device)

    # 첫 호출에는 커널 로딩 시간이 포함되므로 측정 전에 한 번 버린다.
    _ = left @ right
    if device.type == "cuda":
        torch.cuda.synchronize()

    started = time.perf_counter()
    for _ in range(repeat):
        _ = left @ right
    if device.type == "cuda":
        torch.cuda.synchronize()
    elapsed = time.perf_counter() - started

    return elapsed / repeat * 1000


def main() -> None:
    print(f"PyTorch 버전      : {torch.__version__}")
    print(f"CUDA 사용 가능    : {torch.cuda.is_available()}")
    if torch.cuda.is_available():
        print(f"CUDA 런타임 버전  : {torch.version.cuda}")
        print(f"GPU 이름          : {torch.cuda.get_device_name(0)}")

    device = pick_device()
    print(f"선택된 연산 장치  : {device}")

    average_ms = benchmark(device)
    print(f"512x512 행렬 곱   : 평균 {average_ms:.2f} ms")
    print("CPU 환경이라면 이 값이 수십 ms 수준이어도 실습에는 문제가 없다.")


if __name__ == "__main__":
    main()
