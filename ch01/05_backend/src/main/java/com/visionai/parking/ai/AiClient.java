package com.visionai.parking.ai;

import java.io.IOException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.multipart.MultipartFile;

import com.visionai.parking.common.BusinessException;
import com.visionai.parking.common.ErrorCode;

/**
 * FastAPI AI 추론 서버를 호출하는 클라이언트.
 *
 * <p>업무 서버는 이미지 분석 방법을 전혀 모른다. 오직 "이 이미지를 분석해
 * 달라"고 요청하고 결과만 받는다. 덕분에 모델이 바뀌어도 이 클래스 바깥은
 * 수정할 필요가 없다.</p>
 */
@Component
public class AiClient {

    private static final Logger log = LoggerFactory.getLogger(AiClient.class);

    private final RestClient restClient;
    private final AiProperties properties;

    public AiClient(AiProperties properties) {
        this.properties = properties;

        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(properties.connectTimeout());
        factory.setReadTimeout(properties.readTimeout());

        this.restClient = RestClient.builder()
                .baseUrl(properties.baseUrl())
                .requestFactory(factory)
                .build();
    }

    /**
     * 차량 이미지를 AI 서버로 보내 번호판 인식 결과를 받는다.
     *
     * @param file      업로드된 차량 이미지
     * @param cameraId  카메라 식별자
     * @param eventType ENTRY 또는 EXIT
     * @return 인식 결과
     */
    public AiRecognitionResponse recognizePlate(MultipartFile file,
                                                String cameraId,
                                                String eventType) {
        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("file", toResource(file));
        body.add("camera_id", cameraId);
        body.add("event_type", eventType);
        body.add("save_image", "true");

        try {
            AiRecognitionResponse response = restClient.post()
                    .uri(properties.platePath())
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .body(body)
                    .retrieve()
                    .body(AiRecognitionResponse.class);

            if (response == null) {
                throw new BusinessException(ErrorCode.AI_RECOGNITION_FAILED,
                        "AI 서버가 빈 응답을 돌려주었습니다.");
            }
            log.debug("AI 인식 결과: plate={}, decision={}, {}ms",
                    response.plateNumber(), response.decision(), response.elapsedMs());
            return response;

        } catch (RestClientException ex) {
            // 연결 실패, 타임아웃, 4xx/5xx 응답이 모두 여기로 들어온다.
            log.error("AI 서버 호출 실패: {}", ex.getMessage());
            throw new BusinessException(ErrorCode.AI_SERVER_UNAVAILABLE,
                    "AI 추론 서버 호출에 실패했습니다: " + ex.getMessage(), ex);
        }
    }

    /** MultipartFile 을 전송 가능한 리소스로 바꾼다(파일 이름 유지). */
    private ByteArrayResource toResource(MultipartFile file) {
        try {
            byte[] bytes = file.getBytes();
            String filename = file.getOriginalFilename() == null
                    ? "upload.jpg" : file.getOriginalFilename();
            return new ByteArrayResource(bytes) {
                @Override
                public String getFilename() {
                    return filename;
                }
            };
        } catch (IOException ex) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST,
                    "업로드 파일을 읽지 못했습니다.", ex);
        }
    }
}
