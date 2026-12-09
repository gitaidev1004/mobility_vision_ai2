# 비전 AI 풀스택 프로젝트 VOL1 — 3장 실습 소스 코드

교재 **3장 「아파트 방문 차량 예약 및 입주민 주차 관리 — project12」** 의
전체 실습 코드입니다. 교재 본문에 실린 코드와 이 디렉터리의 파일은 같습니다.

## 디렉터리 구성

```
ch03/
├─ 01_dataset/     3.3 아파트 출입구 차량 이미지 생성기
├─ 02_train/       3.3 YOLO 학습 데이터 구성·학습·평가
├─ 03_recognition/ 3.3 탐지·OCR·정규화·등록/예약 대조·성능 측정
├─ 04_ai_server/   3.3 FastAPI 차량 확인 서버
├─ 05_backend/     3.4·3.6 Spring Boot 방문 예약·승인 API, JWT 인증
├─ 06_frontend/    3.5 Vue 3 사용자별 화면
├─ 07_database/    3.2 PostgreSQL 스키마·제약·질의
└─ 08_tests/       3.7 통합 시나리오와 점검 스크립트
```

1장에서 만든 `plate_rules.py`, `confidence_policy.py`, `PlateNumbers.java`,
`common/` 예외 체계는 그대로 복사해 두었습니다. 3장에서 고쳐 쓴 부분은
`ErrorCode.java` 의 오류 코드 표뿐입니다.

## 실행 순서

### 1) 실습 데이터와 비전 파이프라인

```bash
cd ch03
python -m venv .venv && source .venv/bin/activate
pip install -r 04_ai_server/requirements.txt

python 01_dataset/sample_maker.py --count 40 --out data/samples
python 03_recognition/detect_plate.py --image data/samples/gate_001_day.jpg
python 03_recognition/ocr_plate.py   --image data/samples/gate_001_day.jpg
python 03_recognition/run_pipeline.py --image data/samples/gate_016_tilt.jpg
python 03_recognition/evaluate.py --dir data/samples
```

> `models/plate_yolo.pt` 가 없으면 규칙 기반 `EdgePlateDetector` 가, EasyOCR
> 가중치가 없으면 글자판 기반 `TemplateOcrEngine` 이 자동으로 대신 쓰입니다.
> 가중치를 내려받기 전에도 전체 흐름을 끝까지 돌려 볼 수 있습니다.

### 2) 데이터베이스

```bash
psql -U postgres -c "CREATE DATABASE visit_db;"
psql -U parking -d visit_db -f 07_database/01_create_tables.sql
psql -U parking -d visit_db -f 07_database/02_seed_data.sql
psql -U parking -d visit_db -f 07_database/03_query_examples.sql
psql -U parking -d visit_db -f 07_database/04_constraint_tests.sql
```

`04_constraint_tests.sql` 은 **오류가 나는 것이 정상**입니다. 배타 제약,
부분 유일 인덱스, CHECK 제약이 잘못된 데이터를 실제로 거부하는지 확인하는
스크립트입니다.

### 3) AI 추론 서버 (8000 포트)

```bash
cd 04_ai_server
cp .env.example .env     # SERVICE_TOKEN 을 바꾼다
uvicorn app.main:app --reload --port 8000
pytest tests -v
```

### 4) 업무 서버 (8080 포트)

```bash
cd 05_backend
export JWT_SECRET='충분히-긴-비밀키-32바이트-이상-0123456789'
export AI_SERVICE_TOKEN='.env 에 넣은 값과 같게'
./gradlew bootRun
./gradlew test
```

스프링 없이 허용 시간 규칙만 점검하려면 다음을 씁니다.

```bash
javac -encoding UTF-8 -d build/selfcheck \
    src/main/java/com/visionai/parking/domain/visit/policy/*.java \
    tools/VisitWindowSelfCheck.java
java -cp build/selfcheck VisitWindowSelfCheck

javac -encoding UTF-8 -d build/selfcheck \
    src/main/java/com/visionai/parking/security/JwtTokenProvider.java \
    tools/JwtSelfCheck.java
java -cp build/selfcheck JwtSelfCheck
```

### 5) 프런트엔드 (5173 포트)

```bash
cd 06_frontend
npm install
npm run dev
```

시험 계정은 모두 비밀번호가 `visit1234` 입니다.

| 아이디 | 역할 | 세대 |
|---|---|---|
| `hong` | 입주민 | 101동 701호 |
| `hongwife` | 입주민 | 101동 701호(같은 세대, 다른 사람) |
| `lee` | 입주민 | 103동 902호 |
| `staff01` | 관리직원 | - |
| `admin` | 관리자 | - |

### 6) 통합 점검

서버 없이 돌릴 수 있는 것만 모아 둔 묶음입니다.

```bash
python 08_tests/run_all.py
```

서버를 띄운 뒤에는 다음을 돌립니다.

```bash
python 08_tests/api_scenario.py --base http://localhost:8080
python 08_tests/concurrent_booking.py
```

## 이 장에서 꼭 보고 넘어갈 파일

| 파일 | 왜 중요한가 |
|---|---|
| `05_backend/.../visit/VisitAccessPolicy.java` | 역할 검사만으로는 막지 못하는 세대 범위 제한 |
| `05_backend/.../visit/policy/VisitWindowPolicy.java` | 스프링 없이 돌아가는 허용 시간 판정기 |
| `07_database/01_create_tables.sql` | 배타 제약·부분 유일 인덱스로 거는 2중 방어 |
| `03_recognition/fuzzy_plate.py` | 숫자만 흡수하고 한글은 절대 바꾸지 않는 근사 일치 |
| `03_recognition/evaluate.py` | 등록/예약/미등록 3분류를 실제로 재는 평가기 |
