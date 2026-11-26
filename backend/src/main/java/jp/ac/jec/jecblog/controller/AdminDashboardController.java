package jp.ac.jec.jecblog.controller;

import jp.ac.jec.jecblog.dto.DashboardResponse;
import jp.ac.jec.jecblog.service.AdminDashboardService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class AdminDashboardController {
    private final AdminDashboardService service;
    @GetMapping("/api/admin/dashboard")
    public DashboardResponse get() { return service.get(); }
}
