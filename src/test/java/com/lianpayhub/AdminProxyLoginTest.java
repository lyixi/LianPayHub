package com.lianpayhub;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;

import static org.assertj.core.api.Assertions.assertThat;

@ActiveProfiles("prod")
@ContextConfiguration(initializers = MySqlTestDatabase.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "logging.level.root=WARN", "lianpayhub.security.cors-allowed-origin-patterns=",
        "lianpayhub.admin.default-username=proxytest", "lianpayhub.admin.default-password=Local-Test-123"
})
class AdminProxyLoginTest {
    @Value("${local.server.port}") int port;

    @Test
    void acceptsProxiedSameOriginLoginButRejectsCrossOriginRequests() throws Exception {
        var client = HttpClient.newHttpClient();
        var login = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/admin/api/auth/login"))
                .header("Content-Type", "application/json")
                .header("X-Forwarded-Host", "site.example.org")
                .header("X-Forwarded-Proto", "https")
                .header("X-Forwarded-Port", "443")
                .header("X-Real-IP", "192.0.2.12")
                .POST(HttpRequest.BodyPublishers.ofString(
                        "{\"username\":\"proxytest\",\"password\":\"Local-Test-123\"}"));
        var valid = client.send(login.setHeader("Origin", "https://site.example.org").build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(valid.statusCode()).isEqualTo(200);
        assertThat(valid.body()).contains("\"token\"");
        for (String origin : new String[]{"https://other.example.org", "http://site.example.org", "https://site.example.org:8443"}) {
            var rejected = client.send(login.setHeader("Origin", origin).build(), HttpResponse.BodyHandlers.ofString());
            assertThat(rejected.statusCode()).isEqualTo(403);
            assertThat(rejected.body()).isEqualTo("Invalid CORS request");
        }
    }
}
