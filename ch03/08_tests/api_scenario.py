"""실제로 서버를 띄운 뒤 돌리는 통합 시나리오.

Spring Boot(8080)와 FastAPI(8000)가 모두 떠 있어야 한다. 로그인부터
차량 등록, 예약 신청, 승인, 입차 확인까지 한 줄기로 돌린다.

    python 08_tests/api_scenario.py --base http://localhost:8080

의존성은 requests 하나뿐이다. HTTP 호출만 하므로 어떤 언어로 짜도
되지만, 파이썬으로 두면 비전 파이프라인 스크립트와 같은 가상환경에서
돌릴 수 있어 편하다.
"""

from __future__ import annotations

import argparse
import sys
from pathlib import Path

import requests

RESIDENT = ("hong", "visit1234")
STAFF = ("staff01", "visit1234")


class Client:
    """토큰을 들고 다니는 얇은 HTTP 래퍼."""

    def __init__(self, base: str) -> None:
        self.base = base.rstrip("/")
        self.token = ""

    def login(self, login_id: str, password: str) -> dict:
        body = self.post("/api/v1/auth/login",
                         {"loginId": login_id, "password": password})
        self.token = body["accessToken"]
        return body

    def headers(self) -> dict:
        return {"Authorization": f"Bearer {self.token}"} if self.token else {}

    def get(self, path: str, **params) -> object:
        response = requests.get(self.base + path, headers=self.headers(),
                                params=params, timeout=10)
        return self.unwrap(response)

    def post(self, path: str, payload: dict | None = None) -> object:
        response = requests.post(self.base + path, headers=self.headers(),
                                 json=payload, timeout=10)
        return self.unwrap(response)

    def delete(self, path: str) -> object:
        response = requests.delete(self.base + path, headers=self.headers(),
                                   timeout=10)
        return self.unwrap(response)

    def upload(self, path: str, gate_code: str, image: Path) -> object:
        with image.open("rb") as handle:
            response = requests.post(
                self.base + path, headers=self.headers(),
                params={"gateCode": gate_code},
                files={"image": (image.name, handle, "image/jpeg")}, timeout=20)
        return self.unwrap(response)

    @staticmethod
    def unwrap(response: requests.Response) -> object:
        body = response.json()
        if not body.get("success"):
            raise RuntimeError(f"{response.status_code} {body.get('code')} "
                               f"{body.get('message')}")
        return body.get("data")

    def expect_status(self, method: str, path: str, status: int) -> bool:
        """권한 시험용. 특정 상태 코드가 오는지만 본다."""
        response = requests.request(method, self.base + path,
                                    headers=self.headers(), timeout=10)
        ok = response.status_code == status
        print(f"  {method:<6} {path:<34} 기대 {status}  결과 "
              f"{response.status_code}  {'PASS' if ok else 'FAIL'}")
        return ok


def main() -> int:
    parser = argparse.ArgumentParser(description="방문 관리 API 통합 시나리오")
    parser.add_argument("--base", default="http://localhost:8080")
    parser.add_argument("--image", default="data/samples/gate_003_rain.jpg")
    args = parser.parse_args()

    resident = Client(args.base)
    staff = Client(args.base)

    print("[1] 입주민 로그인")
    profile = resident.login(*RESIDENT)
    print(f"    {profile['userName']} ({profile['roleLabel']}) "
          f"{profile['householdName']}")

    print("[2] 차량 등록")
    vehicle = resident.post("/api/v1/vehicles",
                            {"plateNumber": "12가3456", "modelName": "아반떼",
                             "color": "흰색"})
    print(f"    등록 번호 {vehicle['plateNumber']} ({vehicle['usageLabel']})")

    print("[3] 방문 예약 신청")
    visit = resident.post("/api/v1/visits", {
        "plateNumber": "62나6980", "visitorName": "최방문", "purpose": "집들이",
        "visitFrom": "2026-03-12T14:00:00+09:00",
        "visitTo": "2026-03-12T18:00:00+09:00"})
    print(f"    예약 번호 {visit['visitId']} 상태 {visit['statusLabel']}")

    print("[4] 겹치는 시간으로 한 번 더 신청 (거부되어야 한다)")
    try:
        resident.post("/api/v1/visits", {
            "plateNumber": "62나6980",
            "visitFrom": "2026-03-12T16:00:00+09:00",
            "visitTo": "2026-03-12T20:00:00+09:00"})
        print("    FAIL: 중복 예약이 통과했다")
    except RuntimeError as error:
        print(f"    PASS: {error}")

    print("[5] 관리사무소 로그인 후 승인")
    staff.login(*STAFF)
    approved = staff.post(f"/api/v1/visits/{visit['visitId']}/approve")
    print(f"    상태 {approved['statusLabel']}")

    print("[6] 입차 확인")
    result = staff.upload("/api/v1/entries", "GATE-01", Path(args.image))
    print(f"    인식 {result['plateNumber']} 구분 {result['visitClass']} "
          f"판정 {result['verdict']} 통과 {result['allowed']}")

    print("[7] 권한별 접근 시험")
    passed = sum([
        resident.expect_status("GET", "/api/v1/alerts", 403),
        resident.expect_status("GET", "/api/v1/visits/pending", 403),
        resident.expect_status("POST", f"/api/v1/visits/{visit['visitId']}/approve", 403),
        staff.expect_status("GET", "/api/v1/alerts", 200),
        Client(args.base).expect_status("GET", "/api/v1/visits", 401),
    ])
    print(f"    권한 시험 5건 중 {passed}건 통과")

    print("[8] 예약 취소")
    cancelled = resident.delete(f"/api/v1/visits/{visit['visitId']}")
    print(f"    상태 {cancelled['statusLabel']}")
    return 0 if passed == 5 else 1


if __name__ == "__main__":
    try:
        raise SystemExit(main())
    except requests.ConnectionError:
        print("서버에 연결하지 못했다. Spring Boot 와 FastAPI 를 먼저 띄운다.",
              file=sys.stderr)
        raise SystemExit(2)
