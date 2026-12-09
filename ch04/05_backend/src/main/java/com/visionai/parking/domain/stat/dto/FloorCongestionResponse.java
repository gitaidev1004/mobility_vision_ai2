package com.visionai.parking.domain.stat.dto;

/**
 * 층 하나의 잔여 공간과 혼잡도.
 *
 * <p>{@code level} 과 {@code levelLabel} 을 둘 다 보내는 이유는, 화면이 색을
 * 고를 때는 영문 코드가 필요하고 사람에게 보여 줄 때는 한글이 필요하기
 * 때문이다. 프런트에서 번역표를 들고 있으면 등급이 하나 늘 때마다 두 곳을
 * 고쳐야 한다.</p>
 *
 * @param floorNo    층 번호
 * @param floorLabel 화면 표기(B1 등)
 * @param total      전체 면 수
 * @param free       잔여 면 수(보류는 포함하지 않는다)
 * @param occupied   점유 면 수
 * @param uncertain  판정 보류 면 수
 * @param rate       점유율 0.0~1.0
 * @param level      SMOOTH / NORMAL / BUSY / FULL
 * @param levelLabel 여유 / 보통 / 혼잡 / 만차
 */
public record FloorCongestionResponse(
        int floorNo,
        String floorLabel,
        int total,
        int free,
        int occupied,
        int uncertain,
        double rate,
        String level,
        String levelLabel
) {
}
