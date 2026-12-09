import http from './http'

/** 점검·사진 API. */
export const inspectionApi = {
  registerPickup: (contractNo, payload) =>
    http.post(`/rental/contracts/${contractNo}/inspections/pickup`, payload),
  registerReturn: (contractNo, payload) =>
    http.post(`/rental/contracts/${contractNo}/inspections/return`, payload),
  find: (contractNo, type) =>
    http.get(`/rental/contracts/${contractNo}/inspections/${type}`),
  history: (contractNo) =>
    http.get(`/rental/contracts/${contractNo}/inspections`),
  // 인수와 반납의 차이. 반납 화면이 저장 직후 바로 부른다.
  diff: (contractNo) =>
    http.get(`/rental/contracts/${contractNo}/inspections/diff`),
}

export const photoApi = {
  issuePath: (contractNo, type, item) =>
    http.get(`/rental/contracts/${contractNo}/photos/path`,
      { params: { type, item } }),
  register: (contractNo, payload) =>
    http.post(`/rental/contracts/${contractNo}/photos`, payload),
  list: (contractNo) => http.get(`/rental/contracts/${contractNo}/photos`),
  pairs: (contractNo) => http.get(`/rental/contracts/${contractNo}/photos/pairs`),
}
