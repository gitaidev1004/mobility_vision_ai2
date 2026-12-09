# 2장 — AI 스마트 주차장 통합 관리 시스템 (project11)

입차·출차 차량을 자동 인식하고 주차 시간, 요금, 할인, 정기권, 미정산
내역을 관리하는 스마트 주차장 서비스의 전체 소스다.

## 디렉터리

```
01_dataset/       합성 데이터셋 생성과 점검
02_train/         YOLO11 번호판 탐지 모델 학습
03_recognition/   탐지 → 자르기 → OCR → 판정 파이프라인
04_ai_server/     FastAPI 추론 서버
05_backend/       Spring Boot 주차 업무 API
06_frontend/      Vue 3 관리자 화면
07_database/      PostgreSQL 스키마와 질의
08_tests/         통합 시나리오
```

## 외부 모델 없이 끝까지 돌리기

가중치나 OCR 모델을 내려받지 못하는 환경에서도 전 과정이 돌아간다.
`EdgePlateDetector` 와 `TemplateOcrEngine` 이 대체 구현으로 들어가며,
가중치 파일이 생기면 `build_detector` 가 알아서 YOLO 로 갈아탄다.

```bash
# 1) 데이터셋 120장 생성 (주간/야간/역광/기울어짐)
python 01_dataset/sample_maker.py --count 120 --out data/dataset
python 01_dataset/check_dataset.py --dataset data/dataset
python 01_dataset/make_dataset.py --src data/dataset --out data/yolo

# 2) 조건별 성능 측정
cd 03_recognition
PYTHONPATH=. python evaluate.py --dataset ../data/dataset
PYTHONPATH=. python enhance_experiment.py --dataset ../data/dataset
cd ..

# 3) 요금 계산기 경계값 (JDK 만 있으면 된다)
cd 05_backend
javac -encoding UTF-8 -d build/selfcheck \
    src/main/java/com/visionai/parking/domain/parking/fee/FeePolicy.java \
    src/main/java/com/visionai/parking/domain/parking/fee/DiscountKind.java \
    src/main/java/com/visionai/parking/domain/parking/fee/AppliedDiscount.java \
    src/main/java/com/visionai/parking/domain/parking/fee/FeeBreakdown.java \
    src/main/java/com/visionai/parking/domain/parking/fee/ParkingFeeCalculator.java \
    tools/FeeSelfCheck.java
java -Dstdout.encoding=UTF-8 -cp build/selfcheck FeeSelfCheck
cd ..

# 4) 데이터베이스
psql -U parking -d parking_db -f 07_database/01_create_tables.sql
psql -U parking -d parking_db -f 07_database/02_seed_data.sql
psql -U parking -d parking_db -f 07_database/04_constraint_demo.sql

# 5) 통합 시나리오
python 08_tests/run_all.py
```

## 서버 실행

```bash
# AI 추론 서버
cd 04_ai_server && uvicorn app.main:app --reload --port 8000

# 업무 API
cd 05_backend && ./gradlew bootRun

# 관리자 화면
cd 06_frontend && npm install && npm run dev
```

## 2장에서 정한 설계

- **요금 계산기는 순수 자바**다. `domain/parking/fee` 의 다섯 파일은
  스프링도 JPA 도 참조하지 않아, JDK 만으로 경계값 28건을 1초 안에 돌린다.
- **데이터 정합성은 2중 방어**다. 애플리케이션의 `existsBy` 검사와
  데이터베이스의 부분 유일 인덱스·배타 제약·CHECK 제약이 함께 막는다.
- **전처리는 번호판 조각에만** 건다. 장면 전체 보정은 측정에서 성능을
  떨어뜨려 기본값에서 뺐다(2.3 절 (9)).
- **탐지 신뢰도와 인식 신뢰도를 따로 기록**하고, 둘의 곱으로 자동 처리·
  관리자 확인·재촬영을 가른다.
