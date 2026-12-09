package com.visionai.parking.security;

import java.time.Instant;

import com.visionai.parking.common.BusinessException;
import com.visionai.parking.common.ErrorCode;
import com.visionai.parking.domain.household.HouseholdRepository;
import com.visionai.parking.domain.user.AppUser;
import com.visionai.parking.domain.user.AppUserRepository;
import com.visionai.parking.security.dto.LoginRequest;
import com.visionai.parking.security.dto.LoginResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 로그인 처리.
 *
 * <p>아이디가 없을 때와 비밀번호가 틀렸을 때의 응답을 똑같이 만든다.
 * 메시지를 나누면 "아이디가 없습니다"가 돌아오는지로 어떤 아이디가
 * 존재하는지 알아낼 수 있다. 아파트 입주민 아이디는 대개 동호수에서
 * 유추할 수 있어 더 위험하다.</p>
 *
 * <p>한 가지 더 신경 쓸 것이 있다. 없는 아이디일 때 비밀번호 검사를
 * 건너뛰면 응답이 눈에 띄게 빨라진다. 그 시간 차만으로도 아이디의
 * 존재 여부가 드러나므로, 없는 아이디에도 더미 해시로 한 번 검사를
 * 돌려 시간을 맞춘다.</p>
 */
@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    /** 존재하지 않는 계정에도 같은 시간을 쓰기 위한 더미 해시 */
    private static final String DUMMY_HASH =
            "$2a$10$7EqJtq98hPqEX7fNZaFWoOa1rPc0e0h0Cs8y4J3nO9Qm5Z0qGq0vK";

    private final AppUserRepository userRepository;
    private final HouseholdRepository householdRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider tokenProvider;
    private final JwtProperties jwtProperties;

    public AuthService(AppUserRepository userRepository,
                       HouseholdRepository householdRepository,
                       PasswordEncoder passwordEncoder,
                       JwtTokenProvider tokenProvider,
                       JwtProperties jwtProperties) {
        this.userRepository = userRepository;
        this.householdRepository = householdRepository;
        this.passwordEncoder = passwordEncoder;
        this.tokenProvider = tokenProvider;
        this.jwtProperties = jwtProperties;
    }

    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        AppUser user = userRepository.findByLoginId(request.loginId()).orElse(null);
        String hash = user == null ? DUMMY_HASH : user.getPasswordHash();
        boolean matched = passwordEncoder.matches(request.password(), hash);

        if (user == null || !matched || !user.isEnabled()) {
            log.info("로그인 실패: loginId={}", request.loginId());
            throw new BusinessException(ErrorCode.INVALID_CREDENTIALS);
        }

        String token = tokenProvider.issue(user.getId(), user.getLoginId(),
                user.getRole().name(), user.getHouseholdId(), Instant.now());
        String householdName = user.getHouseholdId() == null ? null
                : householdRepository.findById(user.getHouseholdId())
                .map(household -> household.display()).orElse(null);

        return new LoginResponse(token, jwtProperties.accessTtlSeconds(),
                user.getId(), user.getLoginId(), user.getUserName(),
                user.getRole(), user.getRole().label(), user.getHouseholdId(),
                householdName);
    }
}
