package com.visionai.parking.domain.occupancy.policy;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 주차면 점유 판정 규칙(순수 자바 구현).
 *
 * <p>AI 서버의 {@code occupancy.py} 와 같은 규칙을 담는다. 두 벌을 두는 것은
 * 중복이 아니라 방어다. AI 서버는 "이 프레임에서 이 면이 이만큼 덮였다"까지만
 * 책임지고, 그 값을 믿고 잔여 공간을 세는 쪽은 업무 서버다. 면 좌표가 바뀐 뒤
 * 지난 스캔을 다시 채점하거나, AI 서버가 보낸 상태를 검산할 때 이 클래스를
 * 쓴다.</p>
 *
 * <p>스프링 애너테이션이 하나도 없다. 임계값을 하나 바꿀 때마다 컨텍스트를
 * 올려야 한다면 경계값 수십 건을 돌려 볼 엄두가 나지 않는다. JDK 만으로
 * 실행되는 {@code tools/OccupancySelfCheck.java} 가 그 덕을 본다.</p>
 */
public final class OccupancyPolicy {

    private final OccupancyThresholds thresholds;

    public OccupancyPolicy() {
        this(OccupancyThresholds.defaults());
    }

    public OccupancyPolicy(OccupancyThresholds thresholds) {
        this.thresholds = thresholds;
    }

    public OccupancyThresholds thresholds() {
        return thresholds;
    }

    /**
     * IoA 하나를 세 상태 중 하나로 옮긴다.
     *
     * <p>두 임계값 사이를 UNCERTAIN 으로 비워 두는 것이 핵심이다. 경계 하나로
     * 자르면 0.549 와 0.551 이 전혀 다른 안내가 되는데, 그 차이는 측정 잡음의
     * 크기보다 작아 아무 의미가 없다.</p>
     */
    public SlotState classify(double ioa) {
        if (ioa >= thresholds.occupiedIoa()) {
            return SlotState.OCCUPIED;
        }
        if (ioa <= thresholds.freeIoa()) {
            return SlotState.FREE;
        }
        return SlotState.UNCERTAIN;
    }

    /**
     * 한 프레임의 주차면 전체를 판정한다.
     *
     * @param slotCodes 주차면 번호(순서는 {@code polygons} 와 같아야 한다)
     * @param polygons  주차면 다각형
     * @param boxes     차량 탐지 박스
     */
    public List<OccupancyReading> evaluate(List<String> slotCodes,
                                           List<SlotPolygon> polygons,
                                           List<SlotPolygon.Box> boxes) {
        if (slotCodes.size() != polygons.size()) {
            throw new IllegalArgumentException("주차면 번호와 다각형의 수가 다르다");
        }
        int slotCount = polygons.size();
        int boxCount = boxes.size();

        // 1단계: 모든 (주차면, 차량) 쌍의 IoA
        double[][] table = new double[slotCount][boxCount];
        for (int slot = 0; slot < slotCount; slot++) {
            for (int box = 0; box < boxCount; box++) {
                table[slot][box] =
                        polygons.get(slot).intersectionOverArea(boxes.get(box));
            }
        }

        // 2단계: 차량마다 책임질 면을 정한다.
        Map<Integer, List<Integer>> ownerOf = new HashMap<>();
        Set<Integer> straddled = new HashSet<>();
        Set<Integer> merged = new HashSet<>();
        for (int box = 0; box < boxCount; box++) {
            int best = -1;
            double bestValue = 0.0;
            List<Integer> touched = new ArrayList<>();
            for (int slot = 0; slot < slotCount; slot++) {
                double value = table[slot][box];
                if (value > bestValue) {
                    bestValue = value;
                    best = slot;
                }
                if (value >= thresholds.straddleIoa()) {
                    touched.add(slot);
                }
            }
            if (best < 0) {
                continue;
            }
            if (touched.size() < 2) {
                ownerOf.put(box, List.of(best));
                continue;
            }
            // 두 면을 함께 덮은 박스가 '선에 걸친 한 대'인지 '붙어 선 두 대'인지
            // 박스 크기로 가른다. 한 대짜리 박스는 면 하나보다 작다.
            double slotArea = polygons.get(best).area();
            if (slotArea > 0.0
                    && boxes.get(box).area() >= slotArea * thresholds.mergeAreaRatio()) {
                ownerOf.put(box, List.copyOf(touched));
                merged.addAll(touched);
            } else {
                ownerOf.put(box, List.of(best));
                straddled.addAll(touched);
            }
        }

        // 3단계: 면마다 자기가 주인인 차량 중 가장 큰 IoA 로 상태를 정한다.
        List<OccupancyReading> readings = new ArrayList<>(slotCount);
        for (int slot = 0; slot < slotCount; slot++) {
            double raw = 0.0;
            for (int box = 0; box < boxCount; box++) {
                raw = Math.max(raw, table[slot][box]);
            }
            double effective = 0.0;
            int chosen = -1;
            for (Map.Entry<Integer, List<Integer>> entry : ownerOf.entrySet()) {
                if (!entry.getValue().contains(slot)) {
                    continue;
                }
                double value = table[slot][entry.getKey()];
                if (value > effective) {
                    effective = value;
                    chosen = entry.getKey();
                }
            }
            readings.add(new OccupancyReading(slotCodes.get(slot),
                    classify(effective), raw, effective,
                    straddled.contains(slot), merged.contains(slot), chosen));
        }
        return readings;
    }

    /**
     * 잔여 공간을 센다.
     *
     * <p>보류 면은 잔여로 세지 않는다. 안내 화면에 "3면 남음"이라고 띄웠는데
     * 가 보니 없더라는 불만이, "2면 남음 + 1면 확인 필요"보다 훨씬 크다.</p>
     */
    public int countFree(List<OccupancyReading> readings) {
        return (int) readings.stream()
                .filter(reading -> reading.state().countsAsFree())
                .count();
    }

    /** 점유율. 분모는 보류를 포함한 전체 면 수다. */
    public double occupancyRate(List<OccupancyReading> readings) {
        if (readings.isEmpty()) {
            return 0.0;
        }
        long occupied = readings.stream()
                .filter(reading -> reading.state() == SlotState.OCCUPIED)
                .count();
        return (double) occupied / readings.size();
    }
}
