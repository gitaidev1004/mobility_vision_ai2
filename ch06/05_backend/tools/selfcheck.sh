#!/usr/bin/env bash
# 순수 자바 자기 검증 하네스 네 가지를 JDK 만으로 컴파일하고 실행한다.
# 스프링·JPA 에 의존하지 않는 파일만 골라 컴파일하는 것이 핵심이다.
# 그래서 그레이들도, 내려받은 의존성도 필요 없다.
set -e
cd "$(dirname "$0")/.."
J=src/main/java/com/visionai/parking
OUT=build/selfcheck
rm -rf "$OUT"

javac -encoding UTF-8 -d "$OUT" \
    $J/domain/vehicle/PlateNumbers.java \
    $J/domain/rental/RentalRuleException.java \
    $J/domain/rental/match/MatchVerdict.java \
    $J/domain/rental/match/MatchThresholds.java \
    $J/domain/rental/match/ConfusableChars.java \
    $J/domain/rental/match/PlateDiff.java \
    $J/domain/rental/match/PlateMatchResult.java \
    $J/domain/rental/match/PlateMatchPolicy.java \
    $J/domain/rental/contract/ContractStateException.java \
    $J/domain/rental/contract/ContractStatus.java \
    $J/domain/rental/contract/ContractTimeline.java \
    $J/domain/rental/handover/HandoverType.java \
    $J/domain/rental/inspection/InspectionItem.java \
    $J/domain/rental/inspection/ItemCondition.java \
    $J/domain/rental/inspection/ItemResult.java \
    $J/domain/rental/inspection/InspectionSnapshot.java \
    $J/domain/rental/inspection/ItemChange.java \
    $J/domain/rental/inspection/InspectionDiff.java \
    $J/domain/rental/inspection/InspectionComparator.java \
    $J/domain/rental/photo/PhotoPathRule.java \
    tools/PlateMatchSelfCheck.java \
    tools/ContractStateSelfCheck.java \
    tools/InspectionDiffSelfCheck.java \
    tools/PhotoPathSelfCheck.java

for harness in PlateMatchSelfCheck ContractStateSelfCheck \
               InspectionDiffSelfCheck PhotoPathSelfCheck; do
    echo "── $harness ──────────────────────────────────────────"
    java -Dstdout.encoding=UTF-8 -cp "$OUT" "$harness" | tail -1
done
