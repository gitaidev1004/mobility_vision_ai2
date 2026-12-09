# 4장 — 완료

## 최종 산출물
- 교재: build/chapters/ch04/__init__.py + s41~s47.py → 57쪽 (예산 53~59) OK
- 그림: build/figs/make_ch04.py + figs/ch04/*.png 7개 (전부 3300px·600ppi)
- 소스: src/ch04/ 154개 파일(data 제외)

## 실제 실행으로 검증된 것
- python3 -m compileall -q .            → 통과
- javac + java OccupancySelfCheck       → 46건 전부 PASS
- cross_check_policy.py (py↔java 200건) → 최대 차이 0.000e+00, 불일치 0건
- scenario_entry_exit.py                → 34건 PASS
- verify_aggregate.py (psql)            → 집계 전부 일치
- unittest discover (tests)             → 11건 OK
- check_vue.sh (node --check)           → 19개 파일 PASS
- psql 01~06 SQL                        → 제약 11건 의도대로 거부, EXPLAIN 확보
- evaluate_occupancy / compare_metric / tune_threshold → 교재 수치 전부 재현

## 교재에 실린 핵심 측정값 (전부 실측)
- 면 단위 판정 960건: 억제 켬 정확도 92.0 / 정밀도 99.1 / 재현율 88.0 / 오탐률 1.4
  DAY 96.6 · NIGHT 83.1(재현율 73.1) · SHADOW 96.2(오탐률 2.5, 억제 전 12.5)
- IoA vs IoU (임계 0.55): 92.0% vs 83.8% (미탐 72 vs 156)
  차종별 IoA 경차 0.658→밴 0.960 단조 증가 / IoU 0.612→0.546 역전
- 히스테리시스 40면×24프레임: 1프레임 166변경·82헛변경 / 3프레임 42·9 / 4프레임 40·0
- 선 침범 16건 중 0.35 에서 10건 (병합분류 3·야간 2·IoA부족 1), 0.25 면 12건
- EXPLAIN: 부분 인덱스 13 buffers vs 없음 409 buffers (31배)
- 집계 대조: 면 50 vs 입출차 59 → -9, OUTSIDE_SLOT 분류, 번호 미확보 6면

## 예시(실행 불가 환경이라 형식만 맞춘) 출력
- 4.4 의 uvicorn 기동 로그와 /scan 409 응답 (FastAPI 설치 불가)
- 그 사실을 4.4 본문 마지막 단락에 명시해 둠
