import http from './http'

/**
 * 차량번호 인식 API 모듈.
 *
 * 이미지 업로드는 JSON이 아니라 multipart/form-data 로 보내야 한다.
 * Content-Type 을 직접 지정하지 않고 브라우저가 경계 문자열(boundary)을
 * 만들도록 맡기는 것이 핵심이다.
 */
export const recognitionApi = {
  /**
   * 차량 이미지를 업로드하여 번호판을 인식한다.
   *
   * @param {File} file 업로드할 이미지 파일
   * @param {{cameraId?: string, eventType?: string}} options 부가 정보
   * @param {(percent: number) => void} [onProgress] 진행률 콜백
   */
  async recognize(file, options = {}, onProgress) {
    const form = new FormData()
    form.append('file', file)

    const { data, message } = await http.post('/recognitions', form, {
      params: {
        cameraId: options.cameraId ?? 'CAM-01',
        eventType: options.eventType ?? 'ENTRY',
      },
      headers: { 'Content-Type': 'multipart/form-data' },
      timeout: 30000, // 추론은 일반 조회보다 오래 걸린다
      onUploadProgress: (event) => {
        if (onProgress && event.total) {
          onProgress(Math.round((event.loaded * 100) / event.total))
        }
      },
    })
    return { data, message }
  },

  /** 차량번호별 최근 인식 이력 */
  async history(plateNumber) {
    const { data } = await http.get(
      `/recognitions/history/${encodeURIComponent(plateNumber)}`,
    )
    return data ?? []
  },

  /** 관리자 확인이 필요한 인식 건 */
  async reviews() {
    const { data } = await http.get('/recognitions/reviews')
    return data ?? []
  },
}

export default recognitionApi
