import http from './http'

/**
 * 주차 현황 조회 API.
 *
 * 화면이 쓰는 호출을 한곳에 모아 둔다. 컴포넌트가 직접 경로를 적으면
 * 엔드포인트가 바뀔 때 화면을 전부 뒤져야 한다.
 */
export default {
  /**
   * 주차장 전체 현황. 대시보드 한 화면이 이 호출 하나로 그려진다.
   *
   * 층별·종류별을 따로 부르지 않는 이유가 있다. 세 번 부르면 그 사이에
   * 상태가 바뀌어 "전체 12면 남음"인데 층별 합이 11인 화면이 나온다.
   */
  async summary(lotId) {
    const { data } = await http.get(`/lots/${lotId}/summary`)
    return data
  },

  async floors(lotId) {
    const { data } = await http.get(`/lots/${lotId}/floors`)
    return data
  },

  /** 구역의 주차면 배치와 현재 상태. 배치도 화면이 쓴다. */
  async slots(lotId, zoneId) {
    const { data } = await http.get(`/lots/${lotId}/slots`, {
      params: { zoneId },
    })
    return data
  },

  async zones(lotId, floorNo) {
    const { data } = await http.get(`/lots/${lotId}/floors/${floorNo}/zones`)
    return data
  },

  /** 층 하나의 하루 추이. */
  async trend(lotId, floorNo, from, to) {
    const { data } = await http.get(`/lots/${lotId}/floors/${floorNo}/trend`, {
      params: { from, to },
    })
    return data
  },

  /** 시간대별 주차 수요. */
  async demand(lotId, date) {
    const { data } = await http.get(`/lots/${lotId}/demand`, {
      params: { date },
    })
    return data
  },

  /** 면 집계와 입출차 집계의 불일치를 지금 재 본다. */
  async checkMismatch(lotId) {
    const { data } = await http.post(`/lots/${lotId}/mismatch/check`)
    return data
  },

  /** 점유인데 번호를 못 읽은 면. 불일치의 유력한 범인이다. */
  async suspects(lotId) {
    const { data } = await http.get(`/lots/${lotId}/mismatch/suspects`)
    return data
  },
}
