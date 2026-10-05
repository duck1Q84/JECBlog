package jp.ac.jec.jecblog.controller;

import jp.ac.jec.jecblog.dto.ProtectedTestResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/test")
public class TestController {
    @GetMapping("/protected")
    public ProtectedTestResponse protectedEndpoint() {
        return new ProtectedTestResponse("authenticated");
    }
}
