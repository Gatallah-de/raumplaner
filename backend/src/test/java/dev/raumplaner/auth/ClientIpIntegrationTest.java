package dev.raumplaner.auth;

import static org.assertj.core.api.Assertions.assertThat;

import dev.raumplaner.TestcontainersConfiguration;
import dev.raumplaner.support.TestClockConfiguration;
import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;

/**
 * Over real HTTP, because MockMvc skips Tomcat's RemoteIpValve: the client IP for rate limiting
 * comes from X-Real-IP when the request arrives from an internal address (here 127.0.0.1, in
 * Docker Compose the nginx proxy, which always overwrites that header).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "raumplaner.bcrypt-strength=4")
@Import({TestcontainersConfiguration.class, TestClockConfiguration.class})
class ClientIpIntegrationTest {

    @LocalServerPort
    int port;

    @Autowired
    LoginThrottle loginThrottle;

    @BeforeEach
    void reset() {
        loginThrottle.reset();
    }

    private int login(HttpClient client, String email, String realIp) throws Exception {
        HttpResponse<String> csrf = client.send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/auth/csrf")).build(),
                HttpResponse.BodyHandlers.ofString());
        String token = csrf.body().replaceAll(".*\"token\"\\s*:\\s*\"([^\"]+)\".*", "$1");
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/auth/login"))
                .header("Content-Type", "application/json")
                .header("X-XSRF-TOKEN", token)
                .header("X-Real-IP", realIp)
                .POST(HttpRequest.BodyPublishers.ofString(
                        "{\"email\": \"" + email + "\", \"password\": \"wrong password\"}"))
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString()).statusCode();
    }

    @Test
    void theIpFromTheProxyHeaderIsTheOneThatGetsLocked() throws Exception {
        HttpClient client = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
        for (int i = 0; i < 30; i++) {
            assertThat(login(client, "user" + i + "@example.com", "203.0.113.50")).isEqualTo(401);
        }

        assertThat(login(client, "fresh@example.com", "203.0.113.50")).isEqualTo(429);
        // Same TCP client (127.0.0.1), different real IP: not locked. So the header decided.
        assertThat(login(client, "fresh@example.com", "203.0.113.51")).isEqualTo(401);
    }
}
