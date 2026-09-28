package jp.ac.jec.jecblog.controller;

import jakarta.validation.Valid;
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

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse register(@Valid @RequestBody RegisterRequest request) {
        return userService.register(request);
    }
}
