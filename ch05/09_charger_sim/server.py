"""모의 충전기 HTTP 서버 — 표준 라이브러리만 사용한다.

이 장에서 실제로 뜨는 서버는 이것 하나다. FastAPI 로 만든 AI 서버는
설명과 코드로만 다루지만, 충전기 쪽은 실제로 요청을 받아 보지 않으면
재시도·백오프·타임아웃 코드가 맞는지 확인할 방법이 없다. 그래서
`http.server` 만으로 돌아가게 만들었다.

실행
    python3 server.py            # 127.0.0.1:8701
    python3 server.py 8702       # 포트 지정

엔드포인트
    GET  /chargers                   충전기 목록
    GET  /chargers/{id}/status       상태 한 대
    POST /chargers/{id}/start        충전 시작
    POST /chargers/{id}/stop         충전 종료(전류만 끊음)
    GET  /chargers/{id}/meter        적산 전력량
    POST /chargers/{id}/unplug       커넥터 분리(교재 실습용 확장)
    GET  /health                     결함 주입 통계 (결함 주입 대상 아님)
    POST /control/faults             결함 확률 변경 (결함 주입 대상 아님)
    POST /control/reset              전체 초기화 (결함 주입 대상 아님)
"""

from __future__ import annotations

import json
import sys
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, urlparse

from config import HOST, PORT, SimConfig
from fault import FaultInjector
from state import IllegalTransition
from store import ChargerStore

CFG = SimConfig()
STORE = ChargerStore(CFG)
INJECTOR = FaultInjector(timeout_rate=CFG.timeout_rate,
                         fault_rate=CFG.fault_rate, seed=CFG.seed)

#: 결함을 주입하지 않는 경로. 관측·조작용 경로까지 실패하면 실습이 막힌다.
SAFE_PATHS = ("/health", "/control/faults", "/control/reset")


class Handler(BaseHTTPRequestHandler):
    """경로를 읽어 저장소 명령으로 넘기는 얇은 계층."""

    server_version = "ChargerSim/1.0"
    protocol_version = "HTTP/1.1"

    # ------------------------------------------------------------ 공통
    def _send(self, code: int, payload: dict) -> None:
        body = json.dumps(payload, ensure_ascii=False, indent=None).encode("utf-8")
        self.send_response(code)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def log_message(self, fmt: str, *args) -> None:
        """기본 로그는 시각이 길어 교재에 싣기 어렵다. 간결한 형식으로 바꾼다."""
        sys.stderr.write("[sim] %s\n" % (fmt % args))

    def _maybe_fault(self, path: str) -> str:
        """결함 주입 여부를 결정한다. 안전 경로와 명시적 해제는 건너뛴다."""
        if path.startswith(SAFE_PATHS):
            return "OK"
        query = parse_qs(urlparse(self.path).query)
        if query.get("nofault", ["0"])[0] == "1":
            return "OK"
        return INJECTOR.roll()

    # ------------------------------------------------------------ 라우팅
    def do_GET(self) -> None:
        self._route("GET")

    def do_POST(self) -> None:
        self._route("POST")

    def _route(self, method: str) -> None:
        path = urlparse(self.path).path.rstrip("/") or "/"
        verdict = self._maybe_fault(path)

        if verdict == "TIMEOUT":
            # 응답을 보내지 않고 멈춘다. 클라이언트의 타임아웃이 걸려야 한다.
            self.log_message("TIMEOUT 주입 %s %s", method, path)
            time.sleep(CFG.timeout_hang_sec)
            return

        STORE.advance()

        try:
            payload, code = self._dispatch(method, path, verdict)
        except IllegalTransition as exc:
            payload, code = {"error": "ILLEGAL_TRANSITION",
                             "message": str(exc)}, 409
        self._send(code, payload)

    def _dispatch(self, method: str, path: str, verdict: str):
        if path == "/health":
            return {"status": "UP", "simTime": STORE.clock.iso(),
                    "inject": INJECTOR.summary()}, 200

        if path == "/control/reset" and method == "POST":
            INJECTOR.calls = INJECTOR.timeouts = INJECTOR.faults = 0
            return STORE.reset(), 200

        if path == "/control/faults" and method == "POST":
            body = self._body()
            INJECTOR.timeout_rate = float(body.get("timeoutRate",
                                                   INJECTOR.timeout_rate))
            INJECTOR.fault_rate = float(body.get("faultRate",
                                                 INJECTOR.fault_rate))
            return {"timeoutRate": INJECTOR.timeout_rate,
                    "faultRate": INJECTOR.fault_rate}, 200

        if path == "/chargers" and method == "GET":
            return {"stationId": CFG.chargers[0].station_id,
                    "chargers": STORE.list_all(),
                    "simTime": STORE.clock.iso()}, 200

        parts = path.strip("/").split("/")
        if len(parts) == 3 and parts[0] == "chargers":
            charger = STORE.get(parts[1])
            if charger is None:
                return {"error": "CHARGER_NOT_FOUND",
                        "message": f"{parts[1]} 은 등록되지 않은 충전기다"}, 404
            if verdict == "FAULT":
                # 응답은 정상이지만 내용이 고장이다. 재시도로는 풀리지 않는다.
                self.log_message("FAULT 주입 %s", charger.spec.charger_id)
                return STORE.inject_fault(charger), 200
            return self._charger_action(method, parts[2], charger)

        return {"error": "NOT_FOUND", "message": f"{path} 경로가 없다"}, 404

    def _charger_action(self, method: str, action: str, charger):
        if action == "status" and method == "GET":
            return charger.status_json(STORE.clock.now()), 200
        if action == "meter" and method == "GET":
            return charger.meter_json(STORE.clock.now()), 200
        if action == "start" and method == "POST":
            body = self._body()
            result = STORE.start(charger, body.get("plate"))
            return result, (409 if "error" in result else 200)
        if action == "stop" and method == "POST":
            result = STORE.stop(charger)
            return result, (409 if "error" in result else 200)
        if action == "unplug" and method == "POST":
            result = STORE.unplug(charger)
            return result, (409 if "error" in result else 200)
        if action == "recover" and method == "POST":
            return STORE.recover(charger), 200
        return {"error": "METHOD_NOT_ALLOWED",
                "message": f"{method} {action} 는 지원하지 않는다"}, 405

    def _body(self) -> dict:
        length = int(self.headers.get("Content-Length") or 0)
        if length <= 0:
            return {}
        raw = self.rfile.read(length)
        try:
            return json.loads(raw.decode("utf-8"))
        except (ValueError, UnicodeDecodeError):
            return {}


def serve(host: str = HOST, port: int = PORT) -> ThreadingHTTPServer:
    """서버 객체를 만들어 돌려준다. 테스트에서 스레드로 띄우기 쉽게 분리했다."""
    httpd = ThreadingHTTPServer((host, port), Handler)
    httpd.daemon_threads = True
    return httpd


def main() -> int:
    port = int(sys.argv[1]) if len(sys.argv) > 1 else PORT
    httpd = serve(HOST, port)
    print(f"모의 충전기 서버 기동  http://{HOST}:{port}")
    print(f"  충전기 {len(CFG.chargers)}대 · 시간배율 x{CFG.time_scale:.0f} "
          f"· 타임아웃 {CFG.timeout_rate:.0%} · 고장 {CFG.fault_rate:.0%}")
    thread = threading.Thread(target=httpd.serve_forever, daemon=True)
    thread.start()
    try:
        while thread.is_alive():
            thread.join(0.5)
    except KeyboardInterrupt:
        print("\n종료 요청 수신")
    finally:
        httpd.shutdown()
        print("결함 주입 통계:", INJECTOR.summary())
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
