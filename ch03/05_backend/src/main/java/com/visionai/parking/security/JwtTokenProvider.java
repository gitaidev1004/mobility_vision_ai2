package com.visionai.parking.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * JWT 를 만들고 검증하는 기능.
 *
 * <p>외부 JWT 라이브러리를 쓰지 않고 JDK 의 {@link Mac} 만으로 구현했다.
 * 이유는 두 가지다. 첫째, HS256 서명은 '헤더.페이로드'를 HMAC-SHA256 으로
 * 민 뒤 Base64URL 로 적는 것이 전부라 라이브러리가 하는 일이 거의 없다.
 * 둘째, 라이브러리를 걷어 내면 이 클래스가 스프링과 무관해져 JDK 만으로
 * 시험할 수 있다. 토큰 검증은 보안의 길목이라, 고칠 때마다 바로 돌려
 * 볼 수 있는 편이 낫다.</p>
 *
 * <p>운영에서 대칭키(HS256)를 쓸지 비대칭키(RS256)를 쓸지는 서버가 몇
 * 대인가로 갈린다. 토큰을 발급하는 서버와 검증하는 서버가 같으면 대칭키로
 * 충분하다. 검증만 하는 서버가 따로 있으면 그 서버에 비밀키를 복사해야
 * 하므로 그때는 비대칭키로 바꾼다.</p>
 */
public final class JwtTokenProvider {

    private static final String HEADER =
            base64Url("{\"alg\":\"HS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));

    private final byte[] secret;
    private final long accessTtlSeconds;
    private final String issuer;

    public JwtTokenProvider(String secret, long accessTtlSeconds, String issuer) {
        byte[] key = secret == null ? new byte[0]
                : secret.getBytes(StandardCharsets.UTF_8);
        if (key.length < 32) {
            // HS256 의 키는 해시 출력 길이(32바이트) 이상이어야 의미가 있다.
            throw new IllegalArgumentException(
                    "JWT 비밀키는 32바이트 이상이어야 한다(현재 " + key.length + "바이트)");
        }
        this.secret = key;
        this.accessTtlSeconds = accessTtlSeconds;
        this.issuer = issuer;
    }

    /**
     * 토큰을 발급한다.
     *
     * <p>페이로드에 세대 번호까지 담는다. 담지 않으면 요청마다 사용자
     * 테이블을 읽어 세대를 알아내야 하고, 권한 검사가 들어가는 모든
     * 경로에 질의가 하나씩 더 붙는다. 다만 이름이나 전화번호는 담지
     * 않는다. JWT 의 페이로드는 서명만 되어 있을 뿐 암호화되어 있지
     * 않아 누구나 읽을 수 있다.</p>
     */
    public String issue(long userId, String loginId, String role, Long householdId,
                        Instant issuedAt) {
        Map<String, String> claims = new LinkedHashMap<>();
        claims.put("sub", String.valueOf(userId));
        claims.put("uid", loginId);
        claims.put("role", role);
        claims.put("hid", householdId == null ? "" : String.valueOf(householdId));
        claims.put("iss", issuer);
        claims.put("iat", String.valueOf(issuedAt.getEpochSecond()));
        claims.put("exp", String.valueOf(issuedAt.getEpochSecond() + accessTtlSeconds));

        String payload = base64Url(toJson(claims).getBytes(StandardCharsets.UTF_8));
        String signing = HEADER + "." + payload;
        return signing + "." + base64Url(sign(signing));
    }

    /**
     * 토큰을 검증하고 담긴 값을 돌려준다. 잘못된 토큰이면 예외를 던진다.
     *
     * <p>검증 순서가 중요하다. 서명을 먼저 확인하고 그다음에 만료를 본다.
     * 반대로 하면 공격자가 만료 시각만 바꾼 가짜 토큰을 넣었을 때,
     * 서버가 그 값을 믿고 '만료되지 않았다'고 판단한 뒤 서명을 본다.
     * 결과는 같아 보이지만 그사이에 다른 로그나 지표가 남는 구현이
     * 섞이면 정보가 샌다.</p>
     */
    public JwtClaims verify(String token, Instant now) {
        if (token == null || token.isBlank()) {
            throw new JwtException("토큰이 없다");
        }
        String[] parts = token.split("\\.");
        if (parts.length != 3) {
            throw new JwtException("토큰 형식이 올바르지 않다");
        }
        String signing = parts[0] + "." + parts[1];
        byte[] expected = sign(signing);
        byte[] actual = decode(parts[2]);
        // 길이 비교와 내용 비교를 시간이 일정한 함수로 한다. 바이트를
        // 하나씩 돌며 다르면 바로 빠져나오는 비교는 소요 시간으로
        // 맞춘 글자 수가 새어 나간다.
        if (!MessageDigest.isEqual(expected, actual)) {
            throw new JwtException("서명이 일치하지 않는다");
        }

        Map<String, String> claims = parseJson(
                new String(decode(parts[1]), StandardCharsets.UTF_8));
        long exp = Long.parseLong(claims.getOrDefault("exp", "0"));
        if (now.getEpochSecond() >= exp) {
            throw new JwtException("토큰이 만료되었다");
        }
        if (issuer != null && !issuer.equals(claims.get("iss"))) {
            throw new JwtException("발급자가 다르다");
        }

        String householdId = claims.getOrDefault("hid", "");
        return new JwtClaims(
                Long.parseLong(claims.getOrDefault("sub", "0")),
                claims.getOrDefault("uid", ""),
                claims.getOrDefault("role", ""),
                householdId.isEmpty() ? null : Long.parseLong(householdId),
                Instant.ofEpochSecond(exp));
    }

    private byte[] sign(String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
        } catch (Exception ex) {
            throw new IllegalStateException("서명을 만들지 못했다", ex);
        }
    }

    private static String base64Url(byte[] raw) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
    }

    private static byte[] decode(String text) {
        try {
            return Base64.getUrlDecoder().decode(text);
        } catch (IllegalArgumentException ex) {
            throw new JwtException("Base64 해독에 실패했다");
        }
    }

    /** 평평한 문자열 맵만 다루므로 JSON 직렬화를 직접 한다. */
    private static String toJson(Map<String, String> claims) {
        StringBuilder builder = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<String, String> entry : claims.entrySet()) {
            if (!first) {
                builder.append(',');
            }
            first = false;
            builder.append('"').append(entry.getKey()).append("\":\"")
                    .append(escape(entry.getValue())).append('"');
        }
        return builder.append('}').toString();
    }

    private static String escape(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    /** 위에서 만든 모양만 되읽으면 되므로 최소한으로 파싱한다. */
    private static Map<String, String> parseJson(String json) {
        Map<String, String> result = new LinkedHashMap<>();
        String body = json.trim();
        if (body.length() < 2 || body.charAt(0) != '{') {
            throw new JwtException("페이로드가 JSON 이 아니다");
        }
        body = body.substring(1, body.length() - 1);
        for (String pair : body.split(",(?=\")")) {
            int colon = pair.indexOf("\":\"");
            if (colon < 0) {
                continue;
            }
            String key = pair.substring(1, colon);
            String value = pair.substring(colon + 3, pair.length() - 1);
            result.put(key, value.replace("\\\"", "\"").replace("\\\\", "\\"));
        }
        return result;
    }

    /** 토큰에서 꺼낸 값 묶음. */
    public record JwtClaims(long userId, String loginId, String role,
                            Long householdId, Instant expiresAt) {
    }

    /** 토큰이 잘못되었음을 알리는 예외. */
    public static class JwtException extends RuntimeException {
        public JwtException(String message) {
            super(message);
        }
    }
}
