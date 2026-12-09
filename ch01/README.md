# 비전 AI 풀스택 프로젝트 VOL1 — 1장 실습 소스 코드

주차·차량 관리 분야 교재 **1장 「비전 AI 주차·차량 관리 시스템 개발 기반」** 의
전체 실습 코드입니다. 교재 본문에 실린 코드와 이 디렉터리의 파일은 완전히
같습니다.

## 디렉터리 구성

```
ch01/
├─ 01_environment/      1.3 개발 환경 구축 : 설치 확인 스크립트
├─ 02_image_basics/     1.4 이미지 처리 기초 : 입출력·전처리·샘플 생성기
├─ 03_detect_ocr/       1.4 탐지와 OCR : 번호판 탐지, 자르기, 인식, 성능 측정
├─ 04_ai_server/        1.5 FastAPI AI 추론 서버
├─ 05_backend/          1.6 Spring Boot 업무 서버 + PostgreSQL
├─ 06_frontend/         1.7 Vue 3 + Vite 프런트엔드
└─ 07_database/         1.6 PostgreSQL 스키마와 질의 예제
```

## 실행 순서 요약

### 1) 파이썬 가상환경과 의존성

```bash
cd ch01
python -m venv .venv
# 윈도우:  .venv\Scripts\activate
source .venv/bin/activate
pip install -r 01_environment/requirements.txt
python 01_environment/check_env.py
```

### 2) 실습용 샘플 이미지 생성과 비전 처리 확인

```bash
python 02_image_basics/sample_maker.py --count 6 --out data/samples
python 02_image_basics/image_info.py
python 02_image_basics/run_preprocess.py --image data/samples/plates/plate_01_*.jpg
python 03_detect_ocr/test_plate_rules.py
python 03_detect_ocr/detect_plate.py --image data/samples/vehicle_01_normal.jpg
python 03_detect_ocr/ocr_plate.py --image data/samples/vehicle_01_normal.jpg
python 03_detect_ocr/benchmark.py --dir data/samples --repeat 3 --engine stub
```

> `models/plate_yolo.pt` 가 없으면 규칙 기반 대체 탐지기(EdgePlateDetector)가
> 자동으로 사용되므로, 가중치를 내려받기 전에도 전체 흐름을 실습할 수 있습니다.

### 3) 데이터베이스

```bash
psql -U postgres -f 07_database/01_create_database.sql
psql -U parking -d parking_db -f 07_database/02_create_tables.sql
psql -U parking -d parking_db -f 07_database/03_seed_data.sql
psql -U parking -d parking_db -f 07_database/04_query_examples.sql
```

### 4) AI 추론 서버 (8000 포트)

```bash
cd 04_ai_server
cp .env.example .env
pip install -r requirements.txt
uvicorn app.main:app --reload --port 8000
# 브라우저에서 http://localhost:8000/docs 접속
```

### 5) 업무 서버 (8080 포트)

```bash
cd 05_backend
./gradlew bootRun        # 윈도우: gradlew.bat bootRun
./gradlew test           # 단위 테스트
```

### 6) 프런트엔드 (5173 포트)

```bash
cd 06_frontend
npm install
npm run dev
# 브라우저에서 http://localhost:5173 접속
```

## 요구 환경

| 구분 | 버전 |
|------|------|
| Python | 3.12 이상 |
| Zulu OpenJDK | 21 |
| Gradle | 8.14 이상 (Wrapper 사용 권장) |
| Spring Boot | 4.0.x |
| PostgreSQL | 16 이상 |
| Node.js | 20 LTS 이상 |

## 참고

- OCR은 YOLO가 탐지한 번호판 영역에만 적용합니다.
- 주차면 점유 판정은 번호판 인식과 분리된 별도 검출로 처리합니다(4장).
- 모든 시각 데이터는 `timestamptz` 로 저장하고 `Asia/Seoul` 기준으로 표시합니다.
