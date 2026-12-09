# 5장 — 전기차 충전 구역 장기 점유 관리 (project14)

충전 구역의 차량을 인식하고, 충전 예약·등록 차량·충전 상태·충전 완료 시각을
함께 관리해 **충전이 끝났는데 자리를 비우지 않는 차**를 가려 낸다.

이 장의 핵심 난제는 하나다. **"충전이 끝난 시각"과 "차가 떠난 시각"은 다른
데이터에서 온다.** 충전 완료는 충전기 API 가, 차량 체류는 카메라가 알려 준다.
둘을 결합해야 장기 점유를 판정할 수 있고, 둘 중 하나가 없거나 어긋날 때가
운영의 실제 문제다.

## 디렉터리

```
01_dataset/       충전 구역 합성 이미지 생성기
03_recognition/   비전 파이프라인 (구역 점유·번호판·OCR·명부 대조·케이블 지표)
04_ai_server/     FastAPI 분석 서버 + 충전기 연동 모듈(app/charger/)
05_backend/       Spring Boot 업무 서버 + 순수 자바 장기 점유 판정기
06_frontend/      Vue 3 관리자 화면
07_database/      PostgreSQL 스키마·시드·제약 검증·업무 질의
08_tests/         통합 시나리오와 문법 검사
09_charger_sim/   모의 충전기 HTTP 서버 (표준 라이브러리만 사용)
vision/           03_recognition 과 같은 모듈(단독 실행용)
data/             합성 이미지와 정답 (생성물 — 소스 아님)
```

### 패키지 경계가 규칙을 지킨다

`05_backend` 의 자바 패키지는 둘로 갈려 있다.

- `domain.charging.occupancy` — **애너테이션 한 줄 없는 순수 자바**.
  장기 점유 판정기가 여기 있다. JDK 만으로 컴파일되고 실행된다.
- `domain.charging.overstay` — 스프링을 쓰는 서비스·컨트롤러·엔티티.

누군가 `occupancy` 에 스프링 의존성을 들이면 아래 `javac` 명령이 곧바로
깨진다. 지켜야 할 약속을 문서가 아니라 빌드가 검사하게 만든 것이다.

## 실행 순서

### 1) 합성 데이터 생성과 인식 성능 측정

```bash
python3 01_dataset/sample_maker.py --count 140 --out data/dataset
python3 03_recognition/evaluate.py
```

### 2) 장기 점유 판정기 (스프링·Gradle 불필요)

```bash
cd 05_backend
javac -encoding UTF-8 -d build/selfcheck \
    src/main/java/com/visionai/parking/domain/charging/occupancy/*.java \
    tools/OverstaySelfCheck.java tools/OverstayBatch.java
java -Dstdout.encoding=UTF-8 -cp build/selfcheck OverstaySelfCheck
```

경계값 28건이 0.3초 안에 끝난다. 정책 값을 바꿀 때마다 이것부터 돌린다.

### 3) 모의 충전기 서버와 클라이언트

```bash
# 터미널 1
python3 09_charger_sim/server.py

# 터미널 2
python3 08_tests/charger_roundtrip.py
python3 04_ai_server/charger_sync.py --rounds 6 --interval 2
```

5% 타임아웃과 3% 고장이 섞여 들어오므로 재시도 로그가 실제로 찍힌다.

### 4) 데이터베이스

```bash
psql -h localhost -U parking -d postgres -c "CREATE DATABASE charging_db;"
psql -h localhost -U parking -d charging_db -f 07_database/01_create_tables.sql
psql -h localhost -U parking -d charging_db -f 07_database/02_seed_data.sql
psql -h localhost -U parking -d charging_db -f 07_database/03_constraint_checks.sql
psql -h localhost -U parking -d charging_db -f 07_database/04_query_examples.sql
```

`03_constraint_checks.sql` 은 일부러 틀린 데이터를 넣는다. 열두 가지 중
열 가지가 거부되고 두 가지는 의도적으로 성공해야 맞다.

### 5) 통합 시나리오

```bash
python3 09_charger_sim/server.py      # 다른 터미널
python3 08_tests/overstay_scenario.py
```

예약·입차·충전·통신 두절·복구·출차 여섯 구간을 돌리며 판정이
`NONE → GRACE → CANDIDATE → UNKNOWN → CANDIDATE → NONE` 으로 움직이는지
확인한다. 판정은 순수 자바 판정기에 표준 입력으로 넘겨 받는다.

### 6) 프런트엔드 문법 검사

```bash
python3 08_tests/check_frontend.py
```

## 1장에서 이어받은 것

`common/` 예외 체계, `PlateNumbers.java`, `plate_rules.py`,
`confidence_policy.py` 를 그대로 쓴다. 5장에서 고쳐 쓴 곳은 두 군데다.

- `ErrorCode` 를 인터페이스로 빼고 `CommonErrorCode` 가 구현하게 바꿨다.
  자바 enum 은 상속할 수 없어 장마다 고유 오류 코드를 더할 수 없었다.
- `PlateNumbers.requireValid()` 를 더했다. 정규화와 검증을 한 번에 끝낸다.

## 설치할 수 없는 환경에서

FastAPI·PyTorch·Ultralytics·EasyOCR·Spring Boot·Vite 가 없어도 아래는 모두
실제로 돈다.

- 합성 데이터 생성과 인식 성능 측정 (cv2·numpy·PIL 만 사용)
- 장기 점유 판정기 (JDK 만 사용)
- 모의 충전기 서버와 클라이언트 (표준 라이브러리만 사용)
- PostgreSQL 스키마와 제약 검증
- 프런트엔드 문법 검사 (node --check)

탐지기와 OCR 은 Protocol 로 정의돼 있어, 모델이 없으면 OpenCV 윤곽 탐지기와
템플릿 정합 OCR 로 자동으로 내려간다. 어느 구현이 꽂혔는지는 AI 서버의
`/api/v1/bays/health` 가 알려 준다.
