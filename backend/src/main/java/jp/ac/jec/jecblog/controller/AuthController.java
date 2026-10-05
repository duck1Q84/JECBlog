package jp.ac.jec.jecblog.controller;

import jakarta.validation.Valid;
import jp.ac.jec.jecblog.dto.LoginRequest;
import jp.ac.jec.jecblog.dto.LoginResponse;
import jp.ac.jec.jecblog.service.AuthService;
import jp.ac.jec.jecblog.dto.RegisterRequest;
import jp.ac.jec.jecblog.dto.UserResponse;
import jp.ac.jec.jecblog.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {
    private final UserService userService;
    private final AuthService authService;

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request);
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse register(@Valid @RequestBody RegisterRequest request) {
        return userService.register(request);
    }
}
