package com.visionai.parking.domain.occupancy.policy;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 연속 프레임이 같아야 상태를 바꾸는 히스테리시스 상태 기계.
 *
 * <p>카메라는 2초에 한 번 찍는다. 보행자가 빈 면을 가로지르거나 지나가는 차의
 * 그림자가 면에 드리우는 한 프레임을 그대로 반영하면, 안내 화면의 잔여 대수가
 * 쉬지 않고 깜박인다. 측정해 보니 프레임 한 장만 보고 반영할 때 40면 24프레임
 * 에서 상태가 166번 바뀌었고, 그중 82번이 헛변경이었다.</p>
 *
 * <p>연속 3프레임을 요구하면 헛변경이 9번으로 줄고 반영은 약 4초 늦어진다.
 * 주차장에서 4초는 사람이 못 느끼는 지연이므로 이쪽을 택했다.</p>
 *
 * <p>UNCERTAIN 은 상태 변경 후보로 쓰지 않는다. "지금은 모른다"는 직전 확정
 * 상태를 뒤집을 근거가 되지 못하기 때문이다.</p>
 */
public final class SlotStateTracker {

    /** 주차면 하나의 추적 상태. */
    private static final class Track {
        private SlotState state = SlotState.FREE;
        private SlotState pending;
        private int streak;
        private int changes;
    }

    private final int confirmFrames;
    private final Map<String, Track> tracks = new HashMap<>();

    public SlotStateTracker(int confirmFrames) {
        if (confirmFrames < 1) {
            throw new IllegalArgumentException("confirmFrames 는 1 이상이어야 한다");
        }
        this.confirmFrames = confirmFrames;
    }

    public SlotStateTracker(OccupancyThresholds thresholds) {
        this(thresholds.confirmFrames());
    }

    /** 초기 상태를 DB 에서 읽어 넣는다. 서버를 다시 띄워도 이어 세기 위해서다. */
    public void seed(String slotCode, SlotState state) {
        tracks.computeIfAbsent(slotCode, key -> new Track()).state = state;
    }

    /**
     * 한 프레임의 판정을 넣고 확정 상태를 돌려준다.
     *
     * @return 주차면 번호 → 확정 상태(입력 순서를 유지한다)
     */
    public Map<String, SlotState> feed(List<OccupancyReading> readings) {
        Map<String, SlotState> confirmed = new LinkedHashMap<>();
        for (OccupancyReading reading : readings) {
            Track track = tracks.computeIfAbsent(reading.slotCode(),
                    key -> new Track());
            if (reading.state() == SlotState.UNCERTAIN
                    || reading.state() == track.state) {
                track.pending = null;
                track.streak = 0;
            } else {
                if (reading.state() == track.pending) {
                    track.streak++;
                } else {
                    track.pending = reading.state();
                    track.streak = 1;
                }
                if (track.streak >= confirmFrames) {
                    track.state = reading.state();
                    track.pending = null;
                    track.streak = 0;
                    track.changes++;
                }
            }
            confirmed.put(reading.slotCode(), track.state);
        }
        return confirmed;
    }

    public SlotState stateOf(String slotCode) {
        Track track = tracks.get(slotCode);
        return track == null ? SlotState.FREE : track.state;
    }

    /** 확정 상태가 바뀐 총 횟수. 깜박임 측정에 쓴다. */
    public int changeCount() {
        return tracks.values().stream().mapToInt(track -> track.changes).sum();
    }
}
