package com.visionai.parking.domain.lot.dto;

/**
 * 구역 정보. 카메라 한 대가 보는 범위와 같다.
 *
 * @param zoneId   구역 번호
 * @param zoneCode 구역 기호(A, B, C)
 * @param zoneName 구역 이름
 * @param cameraId 이 구역을 보는 카메라
 * @param floorNo  소속 층
 */
public record ZoneResponse(Long zoneId, String zoneCode, String zoneName,
                           String cameraId, int floorNo) {
}
