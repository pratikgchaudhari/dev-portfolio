package dev.portfolio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class ArticleImageTests extends DatabaseTestSupport {
    static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n', 1, 2, 3};

    @TempDir
    static Path content;

    @Autowired
    MockMvc mvc;

    @DynamicPropertySource
    static void contentDirectory(DynamicPropertyRegistry registry) {
        registry.add("portfolio.content-dir", () -> content.toString());
    }

    @BeforeEach
    void writeContent() throws Exception {
        try (var files = Files.walk(content)) {
            for (var file : files.sorted(Comparator.reverseOrder()).toList()) {
                if (!file.equals(content)) Files.delete(file);
            }
        }
        post(
                "published",
                "date: 2020-01-01\n",
                "![Absolute](/images/posts/published/diagram.png)\n\n![Bare](chart.png)");
        image("published", "diagram.png");
        image("published", "photo.JPG");
        image("published", "anim.gif");
        Files.writeString(content.resolve("published/notes.md"), "private notes");
        Files.writeString(content.resolve("published/secret.txt"), "secret");
        Files.writeString(content.resolve("published/drawing.svg"), "<svg><script>alert(1)</script></svg>");
        Files.createDirectories(content.resolve("published/nested"));
        Files.write(content.resolve("published/nested/deep.png"), PNG);

        post("draft", "date: 2020-01-01\ndraft: true\n", "Draft");
        image("draft", "draft.png");
        post("scheduled", "date: 2999-01-01\n", "Later");
        image("scheduled", "scheduled.png");
        image("orphan", "orphan.png");
    }

    @Test
    void servesImagesFromThePublishedArticlesFolder() throws Exception {
        var response = mvc.perform(get("/images/posts/published/diagram.png"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/png"))
                .andExpect(content().bytes(PNG))
                .andExpect(header().string("Cache-Control", "max-age=3600, public"))
                .andReturn()
                .getResponse();
        String lastModified = response.getHeader("Last-Modified");
        assertThat(lastModified).isNotBlank();
        // Unchanged images are revalidated without sending them again.
        mvc.perform(get("/images/posts/published/diagram.png").header("If-Modified-Since", lastModified))
                .andExpect(status().isNotModified());
        mvc.perform(head("/images/posts/published/diagram.png")).andExpect(status().isOk());
        mvc.perform(get("/images/posts/published/photo.JPG"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/jpeg"));
        mvc.perform(get("/images/posts/published/anim.gif"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/gif"));
    }

    @Test
    void newImagesAreServedWithoutARestart() throws Exception {
        mvc.perform(get("/images/posts/published/added-later.png")).andExpect(status().isNotFound());
        image("published", "added-later.png");
        mvc.perform(get("/images/posts/published/added-later.png")).andExpect(status().isOk());
    }

    @Test
    void imagesOfDraftsScheduledPostsAndUnknownArticlesAreHidden() throws Exception {
        mvc.perform(get("/images/posts/draft/draft.png")).andExpect(status().isNotFound());
        mvc.perform(get("/images/posts/scheduled/scheduled.png")).andExpect(status().isNotFound());
        mvc.perform(get("/images/posts/orphan/orphan.png")).andExpect(status().isNotFound());
        mvc.perform(get("/images/posts/published/missing.png")).andExpect(status().isNotFound());
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "/images/posts/published.md",
                "/images/posts/draft.md",
                "/images/posts/published/notes.md",
                "/images/posts/published/secret.txt",
                "/images/posts/published/drawing.svg",
                "/images/posts/published/nested/deep.png",
                "/images/posts/published/.hidden.png",
                "/images/posts/Published/diagram.png",
                "/images/posts/published/../draft/draft.png",
                "/images/posts/published/%2e%2e/draft/draft.png",
                "/images/posts/published/..%2fdraft.md",
                "/images/posts/../posts/draft.md",
                "/images/posts/"
            })
    void neverServesAnythingButPublishedArticleImages(String path) throws Exception {
        int status = mvc.perform(get(path)).andReturn().getResponse().getStatus();
        assertThat(status).as(path).isIn(400, 404);
    }

    @Test
    void siteImagesStillComeFromTheApplication() throws Exception {
        mvc.perform(get("/images/social-card.png"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/png"));
    }

    @Test
    void articlesLinkToTheirOwnFolderForBareImageNames() throws Exception {
        var html = mvc.perform(get("/blog/published"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat(html)
                .contains(
                        "src=\"/images/posts/published/diagram.png\" alt=\"Absolute\"",
                        "src=\"/images/posts/published/chart.png\" alt=\"Bare\"");
    }

    private static void post(String slug, String metadata, String body) throws Exception {
        Files.writeString(
                content.resolve(slug + ".md"),
                "---\ntitle: " + slug + "\nsummary: Summary\n" + metadata + "---\n" + body);
    }

    private static void image(String slug, String file) throws Exception {
        Files.createDirectories(content.resolve(slug));
        Files.write(content.resolve(slug).resolve(file), PNG);
    }
}
