package com.visionai.parking.security;

import com.visionai.parking.domain.user.AppUserRepository;

import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 로그인 아이디로 계정을 찾아 스프링 시큐리티에 넘겨 준다. */
@Service
public class AppUserDetailsService implements UserDetailsService {

    private final AppUserRepository repository;

    public AppUserDetailsService(AppUserRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional(readOnly = true)
    public AppUserDetails loadUserByUsername(String loginId) {
        return repository.findByLoginId(loginId)
                .map(AppUserDetails::from)
                // 없는 아이디와 틀린 비밀번호의 응답을 같게 만들기 위해
                // 여기서 던진 예외는 상위에서 같은 메시지로 바뀐다.
                .orElseThrow(() -> new UsernameNotFoundException("계정을 찾을 수 없다"));
    }
}
