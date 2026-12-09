package com.visionai.parking.ai;

import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

/**
 * AI 추론 서버를 부르는 클라이언트.
 *
 * <p>대조 목록을 요청에 실어 보낸다. AI 서버에 DB 접속 정보를 주지
 * 않기로 한 설계의 귀결이다. 목록이 커지면 요청도 커지므로, 부르는
 * 쪽에서 '지금 필요한 번호'만 추려 넘겨야 한다.</p>
 *
 * <p>AI 서버가 죽었을 때 예외를 올리지 않고 '읽을 수 없음' 응답을
 * 돌려준다. 예외를 올리면 출입구 단말이 500 을 받고 아무것도 하지
 * 못한다. 읽을 수 없음으로 내려보내면 경비실 화면에 수동 확인 창이
 * 뜨고, 사람이 번호를 보고 열어 줄 수 있다. 서비스가 완전히 멈추는
 * 것보다 느리게라도 도는 편이 낫다.</p>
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
                .defaultHeader("X-Service-Token", properties.serviceToken())
                .build();
    }

    /** 사진 한 장을 보내 차량을 확인한다. */
    public AiVerifyResponse verify(String gateCode, byte[] image,
                                   List<String> registered, List<String> reserved) {
        MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        form.add("gate_code", gateCode);
        form.add("registered", String.join(",", registered));
        form.add("reserved", String.join(",", reserved));
        form.add("image", new ByteArrayResource(image) {
            @Override
            public String getFilename() {
                return "entry.jpg";
            }
        });
        return post(properties.verifyPath(), form);
    }

    /** 관리자가 확정한 번호로 대조만 다시 한다. 사진은 보내지 않는다. */
    public AiVerifyResponse rematch(String gateCode, String plateNumber,
                                    List<String> registered, List<String> reserved) {
        MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        form.add("gate_code", gateCode);
        form.add("plate_number", plateNumber);
        form.add("registered", String.join(",", registered));
        form.add("reserved", String.join(",", reserved));
        return post(properties.rematchPath(), form);
    }

    @SuppressWarnings("unchecked")
    private AiVerifyResponse post(String path, MultiValueMap<String, Object> form) {
        try {
            Map<String, Object> body = restClient.post()
                    .uri(path)
                    .header(HttpHeaders.CONTENT_TYPE, MediaType.MULTIPART_FORM_DATA_VALUE)
                    .body(form)
                    .retrieve()
                    .body(Map.class);
            return body == null ? AiVerifyResponse.unavailable()
                    : AiVerifyResponse.from(body);
        } catch (ResourceAccessException ex) {
            log.error("AI 서버 연결 실패: {}{}", properties.baseUrl(), path, ex);
            return AiVerifyResponse.unavailable();
        } catch (RuntimeException ex) {
            log.error("AI 서버 호출 오류: {}", ex.getMessage());
            return AiVerifyResponse.unavailable();
        }
    }
}
