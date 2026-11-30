package jp.ac.jec.jecblog.service;

import java.util.UUID;
import jp.ac.jec.jecblog.dto.*;
import jp.ac.jec.jecblog.exception.InvalidCredentialsException;
import jp.ac.jec.jecblog.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final String dummyHash;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        // Unknown emails still perform BCrypt verification to reduce account-enumeration timing differences.
        this.dummyHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        var user = userRepository.findByEmail(request.email());
        boolean matches = passwordEncoder.matches(request.password(),
                user.map(value -> value.getPasswordHash()).orElse(dummyHash));
        if (user.isEmpty() || !matches || !user.get().isEnabled()) {
            throw new InvalidCredentialsException();
        }
        return new LoginResponse(jwtService.issue(user.get()), "Bearer", LoginUserResponse.from(user.get()));
    }
}
