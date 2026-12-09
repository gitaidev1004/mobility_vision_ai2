# 비전 AI 풀스택 프로젝트 VOL2 — 소스 코드

교재 『비전 AI 풀스택 프로젝트 VOL2 — 주차·차량 관리 분야』에 실린 모든 소스 코드다.
교재의 코드 블록은 이 파일들에서 그대로 뽑아 넣은 것이므로 책과 코드가 어긋나지 않는다.
교재에 발췌로 실린 파일도 여기에는 전문이 들어 있다.

```
vision-ai-vol2/
  ch01/   1장 개발 기반 (공통 자산)
  ch02/   2장 project11  AI 스마트 주차장 통합 관리 시스템
  ch03/   3장 project12  아파트 방문 차량 예약 및 입주민 주차 관리
  ch04/   4장 project13  실시간 주차 공간 및 혼잡도 안내 서비스
  ch05/   5장 project14  전기차 충전 구역 장기 점유 관리
  ch06/   6장 project15  렌터카 인수·반납 자동화 시스템
```

각 장은 **독립 실행**을 전제로 한다. 1장에서 만든 공통 자산(`PlateNumbers`, `plate_rules.py`,
`confidence_policy.py`, 예외 체계)은 각 장 트리에 복사돼 있으므로, 2장만 받아도 그 장은 혼자
돌아간다. 교재 본문에서는 "1장에서 만든 것을 그대로 쓴다"로 넘기고 고쳐 쓴 부분만 설명한다.

## 장 안의 디렉터리

| 디렉터리 | 내용 |
|---|---|
| `01_dataset/` (1장은 `01_environment/`) | 데이터 생성·점검 스크립트 |
| `02_train/` | 모델 학습·평가 |
| `03_recognition/` `03_occupancy/` | 비전 파이프라인 단독 실행 |
| `04_ai_server/` | FastAPI 추론 서버 |
| `05_backend/` | Spring Boot 업무 서버 |
| `06_frontend/` | Vue 3 + Vite 화면 |
| `07_database/` | PostgreSQL 스키마·시드·질의 |
| `08_tests/` | 통합 시나리오 |
| `vision/` | 추론 서버의 비전 모듈을 단독 실행용으로 둔 패키지 |

## 실행 준비

### 파이썬

```
python -m venv .venv
.venv\Scripts\activate          # 윈도우
pip install -r ch02/04_ai_server/requirements.txt
```

### 자바

Zulu OpenJDK 21 과 Gradle 8.14 가 필요하다.

```
cd ch02/05_backend
gradlew bootRun
```

### 데이터베이스

PostgreSQL 16 에서 장마다 데이터베이스를 따로 만든다.

```
psql -U postgres -f ch02/07_database/01_create_tables.sql
```

`EXCLUDE USING gist` 제약을 쓰는 장은 먼저 확장이 필요하다. 스크립트 머리에
`CREATE EXTENSION IF NOT EXISTS btree_gist;` 가 들어 있으므로 슈퍼유저로 한 번 실행하면 된다.

### 프런트엔드

```
cd ch02/06_frontend
npm install
npm run dev
```

## 외부 패키지 없이 돌려 볼 수 있는 것

교재의 터미널 출력 상당수는 **설치 없이 재현된다.** 아래는 표준 라이브러리와
OpenCV·NumPy·Pillow 만으로 돈다.

- 합성 데이터 생성, 라벨 검증, 조건별 성능 평가 (`01_dataset/`, `03_recognition/`)
- 순수 자바 계산기·판정기 하네스 — `javac` 와 `java` 만 있으면 된다
  ```
  cd ch02/05_backend
  javac -encoding UTF-8 -d build/selfcheck src/main/java/.../fee/*.java tools/FeeSelfCheck.java
  java -cp build/selfcheck FeeSelfCheck
  ```
- SQL 전체 (PostgreSQL 16 만 있으면 된다)
- 5장의 모의 충전기 서버 (`ch05/09_charger_sim/`) — `http.server` 기반


