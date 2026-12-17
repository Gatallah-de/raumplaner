package dev.raumplaner.support;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Test-only endpoint under /api/admin/** to check the admin role rule before real admin APIs exist. */
@RestController
class AdminPingTestController {

    @GetMapping("/api/admin/test-ping")
    String ping() {
        return "pong";
    }
}
