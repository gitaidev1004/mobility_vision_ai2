import java.time.Instant;
import java.util.Base64;

import com.visionai.parking.security.JwtTokenProvider;

/**
 * JWT 발급·검증을 JDK 만으로 점검하는 하네스.
 *
 * <p>토큰을 손으로 변조해 보고 서버가 그것을 거부하는지까지 확인한다.
 * 이 시험이 통과한다고 인증이 안전해지는 것은 아니지만, 적어도
 * '서명을 보지 않는 구현'으로 퇴행하는 일은 막아 준다.</p>
 *
 * <pre>
 * javac -encoding UTF-8 -d build/selfcheck \
 *     src/main/java/com/visionai/parking/security/JwtTokenProvider.java \
 *     tools/JwtSelfCheck.java
 * java -cp build/selfcheck JwtSelfCheck
 * </pre>
 */
public final class JwtSelfCheck {

    private static final String SECRET =
            "visit-management-demo-secret-key-0123456789";
    private static final Instant NOW = Instant.parse("2026-03-12T10:00:00Z");

    private static int index;
    private static int passed;
    private static int failed;

    private JwtSelfCheck() {
    }

    public static void main(String[] args) {
        JwtTokenProvider provider = new JwtTokenProvider(SECRET, 1800, "visit-api");
        String token = provider.issue(42L, "hong", "RESIDENT", 7L, NOW);

        System.out.println("발급된 토큰 길이 " + token.length() + "자, 마침표 "
                + token.chars().filter(ch -> ch == '.').count() + "개");
        System.out.println("페이로드 = " + new String(Base64.getUrlDecoder()
                .decode(token.split("\\.")[1])));
        System.out.println();

        JwtTokenProvider.JwtClaims claims = provider.verify(token, NOW.plusSeconds(60));
        check("사용자 번호", claims.userId() == 42L);
        check("로그인 아이디", "hong".equals(claims.loginId()));
        check("역할", "RESIDENT".equals(claims.role()));
        check("세대 번호", claims.householdId() != null && claims.householdId() == 7L);

        check("만료 1초 전 통과", ok(() -> provider.verify(token, NOW.plusSeconds(1799))));
        check("만료 정각 거부", fails(() -> provider.verify(token, NOW.plusSeconds(1800))));
        check("만료 1초 뒤 거부", fails(() -> provider.verify(token, NOW.plusSeconds(1801))));

        String[] parts = token.split("\\.");
        String tampered = parts[0] + "." + Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"sub\":\"1\",\"role\":\"ADMIN\",\"exp\":\"99999999999\"}"
                        .getBytes()) + "." + parts[2];
        check("역할을 ADMIN 으로 바꾼 토큰 거부", fails(() -> provider.verify(tampered, NOW)));

        String noSignature = parts[0] + "." + parts[1] + ".";
        check("서명을 지운 토큰 거부", fails(() -> provider.verify(noSignature, NOW)));
        check("마침표가 모자란 토큰 거부",
                fails(() -> provider.verify(parts[0] + "." + parts[1], NOW)));
        check("빈 토큰 거부", fails(() -> provider.verify("", NOW)));
        check("아무 문자열 거부", fails(() -> provider.verify("Bearer abc.def.ghi", NOW)));

        JwtTokenProvider other =
                new JwtTokenProvider(SECRET.replace('0', '1'), 1800, "visit-api");
        check("다른 비밀키로 만든 토큰 거부",
                fails(() -> provider.verify(other.issue(42L, "hong", "ADMIN", 7L, NOW),
                        NOW)));

        JwtTokenProvider otherIssuer =
                new JwtTokenProvider(SECRET, 1800, "other-api");
        check("발급자가 다른 토큰 거부",
                fails(() -> provider.verify(
                        otherIssuer.issue(42L, "hong", "RESIDENT", 7L, NOW), NOW)));

        check("짧은 비밀키 거부",
                fails(() -> new JwtTokenProvider("short", 1800, "visit-api")));

        String staffToken = provider.issue(9L, "staff01", "STAFF", null, NOW);
        check("세대 없는 계정의 세대 번호는 null",
                provider.verify(staffToken, NOW).householdId() == null);

        System.out.println();
        System.out.println("--------------------------------------------------");
        System.out.printf("총 %d건 중 성공 %d건, 실패 %d건%n", index, passed, failed);
        if (failed > 0) {
            System.exit(1);
        }
    }

    private static boolean ok(Runnable action) {
        try {
            action.run();
            return true;
        } catch (RuntimeException ex) {
            return false;
        }
    }

    private static boolean fails(Runnable action) {
        return !ok(action);
    }

    private static void check(String label, boolean condition) {
        index++;
        if (condition) {
            passed++;
        } else {
            failed++;
        }
        System.out.printf("[%2d] %-34s %s%n", index, label,
                condition ? "PASS" : "FAIL");
    }
}
