package jp.ac.jec.jecblog.controller;

import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Temporary probe for the admin security boundary; no management operations. */
@RestController
public class AdminTestController {
    @GetMapping("/api/admin/test")
    public Map<String, String> test() {
        return Map.of("message", "admin authenticated");
    }
}
