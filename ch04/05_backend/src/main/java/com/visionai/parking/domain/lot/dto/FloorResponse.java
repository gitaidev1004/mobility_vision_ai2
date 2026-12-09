package com.visionai.parking.domain.lot.dto;

/**
 * 층 정보.
 *
 * @param floorId    층 번호(내부)
 * @param floorNo    층 번호
 * @param floorLabel 화면 표기(B1 등)
 * @param totalSlots 그 층의 전체 면 수
 */
public record FloorResponse(Long floorId, int floorNo, String floorLabel,
                            int totalSlots) {
}
