package jp.ac.jec.jecblog.controller;

import jakarta.validation.Valid;
import jp.ac.jec.jecblog.dto.LoginRequest;
import jp.ac.jec.jecblog.dto.LoginResponse;
import jp.ac.jec.jecblog.service.AuthService;
import jp.ac.jec.jecblog.dto.RegisterRequest;
import jp.ac.jec.jecblog.dto.UserResponse;
import jp.ac.jec.jecblog.service.UserService;
import jp.ac.jec.jecblog.service.PasswordResetService;
import jp.ac.jec.jecblog.dto.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {
    private final UserService userService;
    private final AuthService authService;
    private final PasswordResetService passwordResets;

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request);
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse register(@Valid @RequestBody RegisterRequest request) {
        return userService.register(request);
    }

    /** 202 for every valid email, registered or not, so accounts cannot be discovered. */
    @PostMapping("/password-reset/request")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void requestPasswordReset(@Valid @RequestBody PasswordResetRequest request) {
        passwordResets.request(request.email());
    }

    @PostMapping("/password-reset/verify")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void verifyPasswordReset(@Valid @RequestBody PasswordResetTokenRequest request) {
        passwordResets.verify(request.token());
    }

    @PostMapping("/password-reset/confirm")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void confirmPasswordReset(@Valid @RequestBody PasswordResetConfirmRequest request) {
        passwordResets.confirm(request.token(), request.password());
    }
}
