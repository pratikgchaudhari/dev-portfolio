package dev.portfolio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import jakarta.servlet.http.Cookie;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class VisitorControllerTests extends DatabaseTestSupport {
    @TempDir
    static Path fixtureContent;

    @DynamicPropertySource
    static void fixtureContentDirectory(DynamicPropertyRegistry registry) {
        registry.add("portfolio.content-dir", () -> fixtureContent.toString());
    }

    @BeforeEach
    void writeFixtureArticle() throws Exception {
        Files.writeString(
                fixtureContent.resolve("fixture-article.md"),
                "---\ntitle: Fixture article\ndate: 2020-01-01\nsummary: A test article\n---\nBody");
    }

    static final String ARTICLE = "/blog/fixture-article";

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void setup() {
        jdbc.update("DELETE FROM site_visitors");
    }

    @Test
    void firstVisitIssuesPrivateCookieAndCountsTheBrowserOnce() throws Exception {
        var response = mvc.perform(post("/api/visitors").secure(true).header("X-Portfolio-Request", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.visitors").value(1))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().string("X-Robots-Tag", "noindex"))
                .andReturn()
                .getResponse();
        var cookie = response.getCookie(VisitorIdentity.COOKIE);
        assertThat(cookie).isNotNull();
        assertThat(cookie.isHttpOnly()).isTrue();
        assertThat(cookie.getSecure()).isTrue();
        assertThat(response.getHeader("Set-Cookie")).contains("SameSite=Lax", "Max-Age=", "Path=/");
        assertThat(response.getCookie(ReaderIdentity.COOKIE)).isNull();

        for (int i = 0; i < 3; i++) {
            var repeat = mvc.perform(post("/api/visitors").cookie(cookie).header("X-Portfolio-Request", "1"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.visitors").value(1))
                    .andReturn()
                    .getResponse();
            // Returning visitors keep their id and get a refreshed cookie lifetime.
            assertThat(repeat.getCookie(VisitorIdentity.COOKIE).getValue()).isEqualTo(cookie.getValue());
        }
        mvc.perform(post("/api/visitors").header("X-Portfolio-Request", "1"))
                .andExpect(jsonPath("$.visitors").value(2));
    }

    @Test
    void invalidCookiesAreReplacedWithANewVisitor() throws Exception {
        var response = mvc.perform(post("/api/visitors")
                        .cookie(new Cookie(VisitorIdentity.COOKIE, "not-a-uuid"))
                        .header("X-Portfolio-Request", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.visitors").value(1))
                .andReturn()
                .getResponse();
        assertThat(UUID.fromString(response.getCookie(VisitorIdentity.COOKIE).getValue()))
                .isNotNull();
    }

    @Test
    void rejectsRequestsWithoutTheCustomHeaderOrFromOtherSites() throws Exception {
        mvc.perform(post("/api/visitors")).andExpect(status().isForbidden());
        mvc.perform(post("/api/visitors").header("X-Portfolio-Request", "1").header("Sec-Fetch-Site", "cross-site"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/visitors")).andExpect(status().isMethodNotAllowed());
        assertThat(count()).isZero();
    }

    @Test
    void pageLoadsAndArticleEngagementNeverCountVisitors() throws Exception {
        for (var route : new String[] {"/", "/blog", "/books", ARTICLE}) {
            mvc.perform(get(route)).andExpect(status().isOk());
            mvc.perform(head(route)).andExpect(status().isOk());
        }
        var reader = new Cookie(ReaderIdentity.COOKIE, UUID.randomUUID().toString());
        mvc.perform(post("/api/articles/fixture-article/views").cookie(reader).header("X-Portfolio-Request", "1"))
                .andExpect(status().isOk());
        assertThat(count()).isZero();
    }

    @Test
    void visitorsDoNotChangeArticleStats() throws Exception {
        long views = articleViews();
        mvc.perform(post("/api/visitors").header("X-Portfolio-Request", "1")).andExpect(status().isOk());
        assertThat(articleViews()).isEqualTo(views);
    }

    @Test
    void footerShowsTheTotalOnEveryPageWithScript() throws Exception {
        assertThat(page("/")).contains("<span data-visitor-count>0 visitors</span>");
        jdbc.update("INSERT INTO site_visitors (visitor_id, first_seen) VALUES (?, 0)", UUID.randomUUID());
        assertThat(page("/blog")).contains("<span data-visitor-count>1 visitor</span>");
        for (int i = 0; i < 1233; i++) {
            jdbc.update("INSERT INTO site_visitors (visitor_id, first_seen) VALUES (?, 0)", UUID.randomUUID());
        }
        for (var route : new String[] {"/", "/blog", "/books", ARTICLE}) {
            assertThat(page(route))
                    .containsOnlyOnce("data-visitor-count")
                    .contains(
                            "<span data-visitor-count>1,234 visitors</span>",
                            "<script src=\"/visitors.js\" defer></script>");
        }
    }

    private String page(String route) throws Exception {
        return mvc.perform(get(route))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
    }

    private long count() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM site_visitors", Long.class);
    }

    private long articleViews() {
        return jdbc.queryForObject("SELECT COALESCE(SUM(views), 0) FROM article_stats", Long.class);
    }
}
