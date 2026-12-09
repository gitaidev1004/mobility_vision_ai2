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
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.multipart.MultipartFile;

import com.visionai.parking.common.BusinessException;
import com.visionai.parking.common.CommonErrorCode;

/**
 * AI 추론 서버 호출기.
 *
 * <p>AI 서버가 죽어도 업무가 완전히 멈추면 안 된다. 호출이 실패하면 예외를
 * 던지되, 서비스 계층이 그 예외를 받아 "수기 입력" 경로로 빠질 수 있게
 * 오류 코드를 구분해 둔다.</p>
 */
@Component
public class AiClient {

    private static final Logger log = LoggerFactory.getLogger(AiClient.class);

    private final RestClient restClient;
    private final AiProperties properties;

    public AiClient(AiProperties properties) {
        this.properties = properties;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout((int) properties.connectTimeout().toMillis());
        factory.setReadTimeout((int) properties.readTimeout().toMillis());
        this.restClient = RestClient.builder()
                .baseUrl(properties.baseUrl())
                .requestFactory(factory)
                .build();
    }

    /**
     * 사진과 예약 번호를 보내 비교 판정을 받는다.
     *
     * @param reservedPlate 예약 차량번호
     * @param image         인수·반납 현장에서 찍은 사진
     */
    public AiMatchResponse match(String reservedPlate, MultipartFile image) {
        MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        form.add("reservedPlate", reservedPlate);
        form.add("image", asResource(image));
        try {
            return restClient.post()
                    .uri(properties.matchPath())
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .body(form)
                    .retrieve()
                    .body(AiMatchResponse.class);
        } catch (ResourceAccessException error) {
            log.error("AI 서버 연결 실패: {}", error.getMessage());
            throw new BusinessException(CommonErrorCode.AI_SERVER_UNAVAILABLE,
                    "AI 서버에 연결하지 못했다. 번호를 직접 입력해 인수를 진행한다.");
        }
    }

    private ByteArrayResource asResource(MultipartFile image) {
        try {
            byte[] bytes = image.getBytes();
            return new ByteArrayResource(bytes) {
                @Override
                public String getFilename() {
                    return image.getOriginalFilename();
                }
            };
        } catch (IOException error) {
            throw new BusinessException(CommonErrorCode.INVALID_REQUEST,
                    "업로드된 사진을 읽지 못했다.");
        }
    }
}
