import http from './http'

const LOT_ID = Number(import.meta.env.VITE_DEFAULT_LOT_ID ?? 1)

/** 요금 정책 API. */
export default {
  async active() {
    const { data } = await http.get('/parking/fee-policies/active', {
      params: { lotId: LOT_ID },
    })
    return data
  },

  /**
   * 저장하지 않고 대표 구간 금액만 계산한다.
   *
   * 정책 화면에서 값을 바꿀 때마다 부른다. 저장 전에 10분 주차가 얼마가
   * 되는지 보여 주지 않으면, 시간당 요금만 보고 올렸다가 짧은 주차 요금이
   * 두 배가 된 것을 나중에야 알게 된다.
   */
  async simulate(policy) {
    const { data } = await http.put('/parking/fee-policies/simulate', policy)
    return data
  },

  async replace(policy) {
    const { data } = await http.put('/parking/fee-policies', policy, {
      params: { lotId: LOT_ID },
    })
    return data
  },
}
