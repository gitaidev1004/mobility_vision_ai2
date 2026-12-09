import axios from 'axios'

/**
 * AI 추론 서버 직접 호출.
 *
 * 공통 http 인스턴스를 쓰지 않는 이유가 두 가지다. 기본 주소가 다르고,
 * 이미지 업로드는 multipart 라 Content-Type 을 axios 가 직접 정하게
 * 둬야 한다. JSON 헤더를 그대로 두면 경계 문자열이 빠져 서버가 파일을
 * 찾지 못한다.
 */
const ai = axios.create({
  baseURL: import.meta.env.VITE_AI_BASE_URL ?? '/ai',
  timeout: 20000,
})

async function analyze(path, file, cameraId) {
  const form = new FormData()
  form.append('file', file)
  form.append('camera_id', cameraId)
  try {
    const response = await ai.post(path, form)
    return response.data
  } catch (error) {
    const body = error.response?.data
    const wrapped = new Error(body?.message ?? '추론 서버에 연결할 수 없습니다.')
    wrapped.code = body?.code ?? 'AI_UNAVAILABLE'
    throw wrapped
  }
}

export default {
  analyzeEntry(file, cameraId = 'CAM-IN-01') {
    return analyze('/api/v1/recognition/entry', file, cameraId)
  },

  analyzeExit(file, cameraId = 'CAM-OUT-01') {
    return analyze('/api/v1/recognition/exit', file, cameraId)
  },

  async health() {
    const response = await ai.get('/health')
    return response.data
  },
}
