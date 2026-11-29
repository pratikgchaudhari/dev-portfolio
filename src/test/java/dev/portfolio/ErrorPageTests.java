package dev.portfolio;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Runs a real server so Spring Boot's error page handling is exercised end to end.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ErrorPageTests extends DatabaseTestSupport {
    @TempDir
    static Path content;

    @Autowired
    TestRestTemplate http;

    @DynamicPropertySource
    static void contentDirectory(DynamicPropertyRegistry registry) {
        registry.add("portfolio.content-dir", () -> content.toString());
    }

    @BeforeEach
    void brokenPost() throws Exception {
        Files.writeString(content.resolve("broken.md"), "No front matter here");
    }

    @Test
    void serverErrorsShowTheStyledPageWithoutInternalDetails() {
        var response = http.exchange("/blog", HttpMethod.GET, html(), String.class);
        assertThat(response.getStatusCode().value()).isEqualTo(500);
        assertThat(response.getBody())
                .contains("Something went <em>wrong.</em>", "Back home", "noindex")
                .doesNotContain("Whitelabel", "broken.md", "Exception", "Front matter");
    }

    @Test
    void missingPagesStillShowTheNotFoundPage() throws Exception {
        Files.delete(content.resolve("broken.md"));
        var response = http.exchange("/blog/missing", HttpMethod.GET, html(), String.class);
        assertThat(response.getStatusCode().value()).isEqualTo(404);
        assertThat(response.getBody()).contains("Page not <em>found.</em>");
    }

    private static HttpEntity<Void> html() {
        var headers = new HttpHeaders();
        headers.setAccept(List.of(MediaType.TEXT_HTML));
        return new HttpEntity<>(headers);
    }
}
