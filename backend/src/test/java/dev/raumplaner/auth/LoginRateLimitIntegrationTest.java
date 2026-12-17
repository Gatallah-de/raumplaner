package dev.raumplaner.auth;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.raumplaner.support.IntegrationTest;
import dev.raumplaner.user.Role;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

class LoginRateLimitIntegrationTest extends IntegrationTest {

    private static final String PASSWORD = "correct password";

    @BeforeEach
    void users() {
        createUser("sam@example.com", PASSWORD, Role.STUDENT);
        createUser("sophie@example.com", PASSWORD, Role.STAFF);
    }

    private ResultActions login(String email, String password, String ip) throws Exception {
        return mvc.perform(post("/api/auth/login")
                .with(xsrf())
                .with(request -> {
                    request.setRemoteAddr(ip);
                    return request;
                })
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email": "%s", "password": "%s"}
                        """.formatted(email, password)));
    }

    private void failFiveTimes(String email, String ip) throws Exception {
        for (int i = 0; i < 5; i++) {
            login(email, "wrong password", ip).andExpect(status().isUnauthorized());
        }
    }

    @Test
    void fiveWrongPasswordsLockTheAccountEvenForTheRightPasswordAndOtherIps() throws Exception {
        failFiveTimes("sam@example.com", "203.0.113.1");

        login("sam@example.com", PASSWORD, "198.51.100.7")
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "900"))
                .andExpect(jsonPath("$.code").value("LOGIN_LOCKED"))
                .andExpect(jsonPath("$.detail").value("Too many failed login attempts. Try again in 15 minutes."))
                .andExpect(jsonPath("$.retryAfterSeconds").value(900));
        // Another account from another IP is not affected.
        login("sophie@example.com", PASSWORD, "198.51.100.7").andExpect(status().isOk());
    }

    @Test
    void theLockEndsAfterFifteenMinutes() throws Exception {
        failFiveTimes("sam@example.com", "203.0.113.1");
        clock.advance(Duration.ofMinutes(10));
        login("sam@example.com", PASSWORD, "203.0.113.1")
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "300"))
                .andExpect(jsonPath("$.detail").value("Too many failed login attempts. Try again in 5 minutes."));

        clock.advance(Duration.ofMinutes(5));
        login("sam@example.com", PASSWORD, "203.0.113.1").andExpect(status().isOk());
    }

    @Test
    void thirtyFailuresFromOneIpLockThatIpForAllAccounts() throws Exception {
        for (int i = 0; i < 29; i++) {
            login("user" + i + "@example.com", "wrong password", "203.0.113.9").andExpect(status().isUnauthorized());
        }
        // 29 failures from a shared IP: other people there can still log in.
        login("sophie@example.com", PASSWORD, "203.0.113.9").andExpect(status().isOk());

        login("user29@example.com", "wrong password", "203.0.113.9").andExpect(status().isUnauthorized());
        login("sam@example.com", PASSWORD, "203.0.113.9")
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("LOGIN_LOCKED"));
        login("sam@example.com", PASSWORD, "203.0.113.10").andExpect(status().isOk());
    }

    @Test
    void oneAccountGuessedFromASharedIpIsLockedWithoutLockingTheIp() throws Exception {
        failFiveTimes("sam@example.com", "203.0.113.1");
        login("sam@example.com", PASSWORD, "203.0.113.1").andExpect(status().isTooManyRequests());
        login("sophie@example.com", PASSWORD, "203.0.113.1").andExpect(status().isOk());
    }

    @Test
    void unknownAccountsAreLockedTheSameWaySoTheLockRevealsNothing() throws Exception {
        failFiveTimes("nobody@example.com", "203.0.113.1");
        login("nobody@example.com", "anything", "198.51.100.7")
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("LOGIN_LOCKED"));
    }

    @Test
    void emailsAreCountedCaseInsensitively() throws Exception {
        for (String email : new String[] {"Sam@example.com", "SAM@example.com", "sam@EXAMPLE.com", " sam@example.com", "sam@example.com"}) {
            login(email, "wrong password", "203.0.113.1").andExpect(status().isUnauthorized());
        }
        login("sam@example.com", PASSWORD, "198.51.100.7").andExpect(status().isTooManyRequests());
    }

    @Test
    void aSuccessfulLoginResetsTheAccountCounter() throws Exception {
        for (int i = 0; i < 4; i++) {
            login("sam@example.com", "wrong password", "203.0.113." + i).andExpect(status().isUnauthorized());
        }
        login("sam@example.com", PASSWORD, "198.51.100.1").andExpect(status().isOk());
        for (int i = 0; i < 4; i++) {
            login("sam@example.com", "wrong password", "203.0.113." + (10 + i)).andExpect(status().isUnauthorized());
        }
        login("sam@example.com", PASSWORD, "198.51.100.2").andExpect(status().isOk());
    }

    @Test
    void validationErrorsDoNotCountAsFailedAttempts() throws Exception {
        for (int i = 0; i < 6; i++) {
            login("sam@example.com", "", "203.0.113.1").andExpect(status().isBadRequest());
        }
        login("sam@example.com", PASSWORD, "203.0.113.1").andExpect(status().isOk());
        mvc.perform(get("/api/config")).andExpect(status().isOk());
    }
}
