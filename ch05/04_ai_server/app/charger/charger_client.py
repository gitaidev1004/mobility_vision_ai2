"""충전기 API 클라이언트 — 재시도·지수 백오프·타임아웃.

충전기는 주차장 구석의 전봇대에 붙어 있고, 통신은 LTE 모뎀을 탄다.
응답이 늦거나 아예 오지 않는 일이 하루에 몇 번씩 생긴다. 그래서
클라이언트가 지켜야 할 규칙이 세 가지 있다.

1. 타임아웃을 반드시 건다. 걸지 않으면 TCP 기본값까지 기다리다가
   폴링 루프 전체가 멈춘다.
2. 재시도는 지수 백오프로 한다. 간격을 두지 않고 다시 때리면
   모뎀이 더 막힌다.
3. 재시도해도 소용없는 실패는 재시도하지 않는다. 404 와 409 가
   그렇고, 응답 내용이 FAULTED 인 경우도 그렇다.

세 번째가 특히 중요하다. 네트워크 실패와 업무 실패를 한 덩어리로
묶어 재시도하면, 고장난 충전기 한 대 때문에 폴링 주기가 세 배로
늘어난다. 이 모듈은 둘을 다른 예외로 구분한다.

requests 를 쓰지 않고 urllib 로 쓴 이유는, 이 모듈만은 추가 설치 없이
실행해 로그를 직접 확인할 수 있어야 하기 때문이다.
"""

from __future__ import annotations

import json
import logging
import random
import socket
import time
import urllib.error
import urllib.request
from dataclasses import dataclass
from datetime import datetime, timedelta, timezone

try:  # 패키지로 import 될 때와 단독 실행될 때를 모두 받아 준다.
    from .models import ChargerStatus, MeterReading
except ImportError:  # pragma: no cover
    from models import ChargerStatus, MeterReading

KST = timezone(timedelta(hours=9))
log = logging.getLogger("charger.client")

#: 재시도해도 결과가 같은 HTTP 상태. 즉시 포기한다.
NO_RETRY_STATUS = (400, 401, 403, 404, 405, 409, 422)


class ChargerError(Exception):
    """충전기 연동 실패의 최상위."""


class ChargerTimeout(ChargerError):
    """응답이 오지 않았다. 재시도 대상이다."""


class ChargerUnavailable(ChargerError):
    """연결 자체가 되지 않았다. 재시도 대상이다."""


class ChargerRejected(ChargerError):
    """충전기가 업무 규칙으로 거절했다. 재시도 대상이 아니다."""

    def __init__(self, status: int, payload: dict) -> None:
        super().__init__(f"HTTP {status} {payload.get('error', '')}")
        self.status = status
        self.payload = payload


@dataclass(frozen=True)
class RetryPolicy:
    """재시도 정책. 값을 밖으로 빼 두면 운영 중에 조정할 수 있다."""

    attempts: int = 3            # 최초 1회 + 재시도 2회
    timeout_sec: float = 2.0     # 한 번의 요청이 기다리는 최대 시간
    base_backoff: float = 0.4    # 첫 재시도 전 대기
    multiplier: float = 2.0      # 매 재시도마다 곱할 배수
    max_backoff: float = 3.0     # 대기 상한
    jitter: float = 0.25         # 흔들림 비율. 여러 대가 동시에 때리는 것을 막는다.

    def wait_for(self, attempt: int, rng: random.Random) -> float:
        """attempt(1부터) 실패 뒤 기다릴 초를 계산한다."""
        raw = self.base_backoff * (self.multiplier ** (attempt - 1))
        raw = min(raw, self.max_backoff)
        spread = raw * self.jitter
        return max(0.0, raw + rng.uniform(-spread, spread))


class ChargerClient:
    """모의·실제 충전기 API 를 같은 방식으로 호출한다."""

    def __init__(self, base_url: str, policy: RetryPolicy | None = None,
                 api_key: str | None = None, seed: int | None = None) -> None:
        self.base_url = base_url.rstrip("/")
        self.policy = policy or RetryPolicy()
        self.api_key = api_key
        self._rng = random.Random(seed)
        self.stats = {"calls": 0, "retries": 0, "timeouts": 0,
                      "rejected": 0, "failed": 0}

    # ------------------------------------------------------------ 엔드포인트
    def list_chargers(self) -> list[dict]:
        return self._request("GET", "/chargers").get("chargers", [])

    def status(self, charger_id: str) -> ChargerStatus:
        payload = self._request("GET", f"/chargers/{charger_id}/status")
        return ChargerStatus.from_json(payload, received_at=datetime.now(KST))

    def meter(self, charger_id: str) -> MeterReading:
        return MeterReading.from_json(
            self._request("GET", f"/chargers/{charger_id}/meter"))

    def start(self, charger_id: str, plate: str | None = None) -> ChargerStatus:
        payload = self._request("POST", f"/chargers/{charger_id}/start",
                                {"plate": plate})
        return ChargerStatus.from_json(payload)

    def stop(self, charger_id: str) -> ChargerStatus:
        payload = self._request("POST", f"/chargers/{charger_id}/stop")
        return ChargerStatus.from_json(payload)

    def unplug(self, charger_id: str) -> ChargerStatus:
        payload = self._request("POST", f"/chargers/{charger_id}/unplug")
        return ChargerStatus.from_json(payload)

    def health(self) -> dict:
        return self._request("GET", "/health")

    def reset(self) -> dict:
        """모의 서버 초기화. 실제 충전기에는 없는 실습용 경로다."""
        return self._request("POST", "/control/reset")

    # ------------------------------------------------------------ 전송
    def _request(self, method: str, path: str, body: dict | None = None) -> dict:
        """재시도를 감싼 한 번의 논리적 호출."""
        self.stats["calls"] += 1
        last: Exception | None = None
        for attempt in range(1, self.policy.attempts + 1):
            try:
                return self._once(method, path, body)
            except ChargerRejected:
                # 업무 거절은 재시도하지 않는다. 결과가 달라지지 않는다.
                self.stats["rejected"] += 1
                raise
            except (ChargerTimeout, ChargerUnavailable) as exc:
                last = exc
                if isinstance(exc, ChargerTimeout):
                    self.stats["timeouts"] += 1
                if attempt == self.policy.attempts:
                    break
                wait = self.policy.wait_for(attempt, self._rng)
                self.stats["retries"] += 1
                log.warning("%s %s 실패(%s) — %d/%d 회, %.2f초 후 재시도",
                            method, path, type(exc).__name__, attempt,
                            self.policy.attempts, wait)
                time.sleep(wait)
        self.stats["failed"] += 1
        log.error("%s %s 최종 실패: %s", method, path, last)
        raise ChargerUnavailable(f"{method} {path} {self.policy.attempts}회 실패") \
            from last

    def _once(self, method: str, path: str, body: dict | None) -> dict:
        """실제 한 번의 HTTP 왕복. 예외를 우리 체계로 번역한다."""
        url = self.base_url + path
        data = None
        headers = {"Accept": "application/json"}
        if body is not None:
            data = json.dumps(body, ensure_ascii=False).encode("utf-8")
            headers["Content-Type"] = "application/json; charset=utf-8"
        if self.api_key:
            headers["X-Api-Key"] = self.api_key
        request = urllib.request.Request(url, data=data, headers=headers,
                                         method=method)
        try:
            with urllib.request.urlopen(request,
                                        timeout=self.policy.timeout_sec) as resp:
                raw = resp.read().decode("utf-8")
            return json.loads(raw) if raw else {}
        except urllib.error.HTTPError as exc:
            payload = _safe_json(exc)
            if exc.code in NO_RETRY_STATUS:
                raise ChargerRejected(exc.code, payload) from exc
            raise ChargerUnavailable(f"HTTP {exc.code}") from exc
        except socket.timeout as exc:
            raise ChargerTimeout(f"{self.policy.timeout_sec}초 안에 응답 없음") \
                from exc
        except urllib.error.URLError as exc:
            if isinstance(exc.reason, socket.timeout):
                raise ChargerTimeout(
                    f"{self.policy.timeout_sec}초 안에 응답 없음") from exc
            raise ChargerUnavailable(str(exc.reason)) from exc
        except (TimeoutError, ConnectionError) as exc:
            raise ChargerUnavailable(str(exc)) from exc

    def report(self) -> str:
        """호출 통계를 한 줄로. 폴링 루프 종료 시 로그에 남긴다."""
        s = self.stats
        return (f"호출 {s['calls']}건 · 재시도 {s['retries']}회 · "
                f"타임아웃 {s['timeouts']}회 · 거절 {s['rejected']}건 · "
                f"최종실패 {s['failed']}건")


def _safe_json(exc: urllib.error.HTTPError) -> dict:
    try:
        return json.loads(exc.read().decode("utf-8"))
    except Exception:  # noqa: BLE001 - 본문이 비어 있거나 HTML 인 경우
        return {}
