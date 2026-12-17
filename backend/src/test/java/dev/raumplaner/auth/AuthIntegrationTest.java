package dev.raumplaner.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.raumplaner.support.IntegrationTest;
import dev.raumplaner.user.Role;
import dev.raumplaner.user.User;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MvcResult;

class AuthIntegrationTest extends IntegrationTest {

    private static final String PASSWORD = "correct horse battery";

    private static String registerJson(String email, String password, String displayName) {
        return """
                {"email": "%s", "password": "%s", "displayName": "%s"}
                """.formatted(email, password, displayName);
    }

    private static String loginJson(String email, String password) {
        return """
                {"email": "%s", "password": "%s"}
                """.formatted(email, password);
    }

    @Nested
    class Register {

        @Test
        void createsStudentAndStoresOnlyABcryptHash() throws Exception {
            mvc.perform(post("/api/auth/register")
                            .with(xsrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(registerJson("  Ada@Example.com ", PASSWORD, "Ada")))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.email").value("ada@example.com"))
                    .andExpect(jsonPath("$.role").value("STUDENT"))
                    .andExpect(jsonPath("$.password").doesNotExist())
                    .andExpect(jsonPath("$.passwordHash").doesNotExist());

            User saved = users.findByEmail("ada@example.com").orElseThrow();
            assertThat(saved.getPasswordHash()).startsWith("$2").isNotEqualTo(PASSWORD);
            assertThat(passwordEncoder.matches(PASSWORD, saved.getPasswordHash())).isTrue();
        }

        @Test
        void rejectsDuplicateEmailIgnoringCase() throws Exception {
            createUser("ada@example.com", PASSWORD, Role.STUDENT);

            mvc.perform(post("/api/auth/register")
                            .with(xsrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(registerJson("ADA@example.com", PASSWORD, "Ada")))
                    .andExpect(status().isConflict())
                    .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.code").value("EMAIL_TAKEN"));
        }

        @Test
        void reportsEveryInvalidField() throws Exception {
            mvc.perform(post("/api/auth/register")
                            .with(xsrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(registerJson("not-an-email", "short", "")))
                    .andExpect(status().isBadRequest())
                    .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.status").value(400))
                    .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                    .andExpect(jsonPath("$.errors[*].field", containsInAnyOrder("email", "password", "displayName")));
        }

        @Test
        void rejectsPasswordsLongerThanBcryptCanHandle() throws Exception {
            String tooLong = "ä".repeat(37); // 37 characters, 74 bytes in UTF-8

            mvc.perform(post("/api/auth/register")
                            .with(xsrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(registerJson("ada@example.com", tooLong, "Ada")))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0].field").value("password"));
        }

        @Test
        void requiresCsrfToken() throws Exception {
            // No token at all
            mvc.perform(post("/api/auth/register")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(registerJson("ada@example.com", PASSWORD, "Ada")))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("CSRF_INVALID"));
        }
    }

    @Nested
    class Login {

        @Test
        void fullSessionLifecycle() throws Exception {
            createUser("ada@example.com", PASSWORD, Role.STAFF);

            MvcResult login = mvc.perform(post("/api/auth/login")
                            .with(xsrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(loginJson("ADA@example.com", PASSWORD)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.email").value("ada@example.com"))
                    .andExpect(jsonPath("$.role").value("STAFF"))
                    .andReturn();
            MockHttpSession session = (MockHttpSession) login.getRequest().getSession(false);
            assertThat(session).isNotNull();

            mvc.perform(get("/api/auth/me").session(session))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.email").value("ada@example.com"));

            mvc.perform(post("/api/auth/logout").session(session).with(xsrf()))
                    .andExpect(status().isNoContent());

            mvc.perform(get("/api/auth/me").session(session))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        }

        @Test
        void changesSessionIdOnLogin() throws Exception {
            createUser("ada@example.com", PASSWORD, Role.STUDENT);
            MockHttpSession before = new MockHttpSession();
            String idBefore = before.getId();

            MvcResult login = mvc.perform(post("/api/auth/login")
                            .session(before)
                            .with(request -> {
                                // Like a browser that sends the session cookie of an existing session.
                                request.setRequestedSessionId(idBefore);
                                request.setRequestedSessionIdValid(true);
                                request.setRequestedSessionIdFromCookie(true);
                                return request;
                            })
                            .with(xsrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(loginJson("ada@example.com", PASSWORD)))
                    .andExpect(status().isOk())
                    .andReturn();

            assertThat(login.getRequest().getSession(false).getId()).isNotEqualTo(idBefore);
        }

        @Test
        void wrongPasswordAndUnknownUserGiveTheSameAnswer() throws Exception {
            createUser("ada@example.com", PASSWORD, Role.STUDENT);

            for (String email : new String[] {"ada@example.com", "nobody@example.com"}) {
                mvc.perform(post("/api/auth/login")
                                .with(xsrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(loginJson(email, "wrong password!")))
                        .andExpect(status().isUnauthorized())
                        .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                        .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
                        .andExpect(jsonPath("$.detail").value("Invalid email or password"));
            }
        }

        @Test
        void realCsrfRoundTripWithCookieAndHeader() throws Exception {
            createUser("ada@example.com", PASSWORD, Role.STUDENT);

            MvcResult csrfResult = mvc.perform(get("/api/auth/csrf"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.headerName").value("X-XSRF-TOKEN"))
                    .andExpect(cookie().exists("XSRF-TOKEN"))
                    .andExpect(cookie().httpOnly("XSRF-TOKEN", false))
                    .andReturn();
            Cookie xsrf = csrfResult.getResponse().getCookie("XSRF-TOKEN");

            // The browser sends the cookie back and the frontend copies its value into the header.
            mvc.perform(post("/api/auth/login")
                            .cookie(xsrf)
                            .header("X-XSRF-TOKEN", xsrf.getValue())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(loginJson("ada@example.com", PASSWORD)))
                    .andExpect(status().isOk())
                    .andExpect(cookie().exists("XSRF-TOKEN")); // rotated on login

            mvc.perform(post("/api/auth/login")
                            .cookie(xsrf)
                            .header("X-XSRF-TOKEN", "forged")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(loginJson("ada@example.com", PASSWORD)))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("CSRF_INVALID"));
        }
    }

    @Nested
    class Roles {

        @Test
        void anonymousGets401() throws Exception {
            mvc.perform(get("/api/admin/test-ping"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        }

        @Test
        void studentAndStaffGet403OnAdminRoutes() throws Exception {
            for (Role role : new Role[] {Role.STUDENT, Role.STAFF}) {
                User u = createUser(role.name().toLowerCase() + "@example.com", PASSWORD, role);
                mvc.perform(get("/api/admin/test-ping").with(user(principal(u))))
                        .andExpect(status().isForbidden())
                        .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                        .andExpect(jsonPath("$.code").value("FORBIDDEN"));
            }
        }

        @Test
        void adminPasses() throws Exception {
            User admin = createUser("admin@example.com", PASSWORD, Role.ADMIN);
            mvc.perform(get("/api/admin/test-ping").with(user(principal(admin))))
                    .andExpect(status().isOk())
                    .andExpect(content().string("pong"));
        }

        @Test
        void meReturnsTheLoggedInUser() throws Exception {
            User staff = createUser("staff@example.com", PASSWORD, Role.STAFF);
            mvc.perform(get("/api/auth/me").with(user(principal(staff))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(staff.getId()))
                    .andExpect(jsonPath("$.role").value("STAFF"))
                    .andExpect(jsonPath("$.*", hasItem("staff@example.com")));
        }
    }
}
