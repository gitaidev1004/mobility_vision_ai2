# 6장 — 완료

## 본문
build/chapters/ch06/{__init__, s61 … s67}.py
`cd /home/claude/work/build && python3 build_one.py 06` → 57쪽 (예산 53~59) OK

## 그림
build/figs/make_ch06.py → build/figs/ch06/*.png 7장, 전부 3300px·600ppi
dashboard / pickup / verify / inspection (브라우저 틀 4장) + erd / state_machine / confusion

## 실제 실행으로 검증한 것
- python3 -m compileall -q .                      : 통과
- 05_backend/tools/selfcheck.sh                   : 하네스 4종 102건 전부 PASS
  (PlateMatch 32, ContractState 25, InspectionDiff 29, PhotoPath 16)
- 03_recognition/crosscheck_vectors.py            : 자바↔파이썬 벡터 32/32 일치
- 08_tests/crosscheck_rules.py                    : 전이표 20/20 일치
- 08_tests/run_all.py                             : 시나리오 9개 / 검증 47건 전부 PASS
- 02_train/evaluate_detect.py --ablation          : 8/41 → 32/41 → 41/41
- 03_recognition/evaluate_match.py                : 문자 38/41, 위험한 오류 0%, 불편한 오류 6.9%
- 06_frontend/check_syntax.sh                     : node --check 26개 전부 통과
- 07_database/01~04.sql (psql rental_db)          : 스키마·시드·제약 14건 거부·질의 7종

## 예시 출력(실행 불가 환경이라 형식만 맞춘 것)
- 6.3 (8) FastAPI uvicorn 기동과 curl 응답  ← 본문에 "예시 출력"이라고 밝혀 둠
- Spring Boot·Gradle·Vite 는 의존성을 내려받을 수 없어 실행하지 않았다
