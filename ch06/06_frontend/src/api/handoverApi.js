import http from './http'

/**
 * 인수·반납 API.
 *
 * 사진을 보내는 경로와 번호를 직접 넣는 경로를 둘 다 둔다. AI 서버가 멈췄을 때
 * 업무까지 멈추면 안 되기 때문이다.
 */
export const handoverApi = {
  pickupWithPhoto(contractNo, request, file) {
    const form = new FormData()
    form.append('request', new Blob([JSON.stringify(request)],
      { type: 'application/json' }))
    form.append('image', file)
    return http.post(`/rental/contracts/${contractNo}/pickup`, form, {
      headers: { 'Content-Type': 'multipart/form-data' },
      timeout: 30000, // 사진 업로드는 기본 타임아웃보다 넉넉히 준다
    })
  },

  pickupManual: (contractNo, request) =>
    http.post(`/rental/contracts/${contractNo}/pickup`, request),

  pickupAfterApproval: (contractNo, request) =>
    http.post(`/rental/contracts/${contractNo}/pickup/after-approval`, request),

  returnWithPhoto(contractNo, request, file) {
    const form = new FormData()
    form.append('request', new Blob([JSON.stringify(request)],
      { type: 'application/json' }))
    form.append('image', file)
    return http.post(`/rental/contracts/${contractNo}/return`, form, {
      headers: { 'Content-Type': 'multipart/form-data' },
      timeout: 30000,
    })
  },

  returnManual: (contractNo, request) =>
    http.post(`/rental/contracts/${contractNo}/return`, request),

  history: (contractNo) => http.get(`/rental/contracts/${contractNo}/handovers`),
}

export const verifyApi = {
  pending: () => http.get('/rental/verifications/pending'),
  historyOf: (contractNo) =>
    http.get(`/rental/verifications/contracts/${contractNo}`),
  approve: (id, decision) =>
    http.post(`/rental/verifications/${id}/approve`, decision),
  reject: (id, decision) =>
    http.post(`/rental/verifications/${id}/reject`, decision),
}
