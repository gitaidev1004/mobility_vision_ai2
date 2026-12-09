package com.visionai.parking.security.dto;

import com.visionai.parking.domain.user.UserRole;

/**
 * 로그인 응답.
 *
 * <p>토큰과 함께 역할·세대를 내려 준다. 화면이 메뉴를 그리려면 역할을
 * 알아야 하는데, 토큰을 프런트엔드에서 풀어 읽게 하면 Base64 해독
 * 코드가 화면 쪽에 생긴다. 서버가 한 번 내려 주는 편이 단순하다.</p>
 *
 * <p>다만 화면이 내려받은 역할로 메뉴만 가린다는 점을 잊으면 안 된다.
 * 실제 권한은 서버가 매 요청마다 토큰으로 다시 확인한다.</p>
 */
public record LoginResponse(String accessToken, long expiresInSeconds,
                            Long userId, String loginId, String userName,
                            UserRole role, String roleLabel, Long householdId,
                            String householdName) {
}
