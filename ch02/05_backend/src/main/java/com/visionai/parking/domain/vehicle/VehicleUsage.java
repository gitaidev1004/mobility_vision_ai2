package com.visionai.parking.domain.vehicle;

/**
 * 차량 사용 구분. PostgreSQL 의 vehicle_usage ENUM 타입과 짝을 이룬다.
 */
public enum VehicleUsage {
    /** 자가용 */
    PRIVATE,
    /** 영업용(택배, 화물 등) */
    COMMERCIAL,
    /** 렌터카 */
    RENTAL,
    /** 확인 필요 */
    UNKNOWN;

    /**
     * 차량번호의 용도 문자로 사용 구분을 추정한다.
     *
     * @param plateNumber 정규화된 차량번호
     * @return 추정된 사용 구분
     */
    public static VehicleUsage fromPlateNumber(String plateNumber) {
        String value = PlateNumbers.core(plateNumber);
        for (char ch : value.toCharArray()) {
            if (ch >= '가' && ch <= '힣') {
                if ("허하호".indexOf(ch) >= 0) {
                    return RENTAL;
                }
                if ("바사아자배".indexOf(ch) >= 0) {
                    return COMMERCIAL;
                }
                return PRIVATE;
            }
        }
        return UNKNOWN;
    }
}
