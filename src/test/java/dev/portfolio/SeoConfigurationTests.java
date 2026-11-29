package dev.portfolio;

import static org.assertj.core.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.web.server.ResponseStatusException;

class SeoConfigurationTests {
    @ParameterizedTest
    @ValueSource(
            strings = {
                "notnullpratik.dev",
                "ftp://example.com",
                "https://user:password@example.com",
                "https://example.com/path",
                "https://example.com?query=yes",
                "https://example.com#fragment",
                "https:///"
            })
    void rejectsInvalidPublicOrigins(String origin) {
        assertThatThrownBy(() -> service(origin, true)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void missingDomainDoesNotInventCanonicalUrlsOrPublishASitemap() {
        var seo = service("", true);
        assertThat(seo.home().canonicalUrl()).isNull();
        assertThat(seo.home().structuredData()).isNull();
        assertThat(seo.home().robots()).isEqualTo("noindex, follow");
        var crawl = new CrawlController(null, seo, TestProperties.portfolio("", true));
        assertThat(crawl.robots()).doesNotContain("Sitemap:", "Disallow: /\n");
        assertThatThrownBy(crawl::sitemap)
                .isInstanceOf(ResponseStatusException.class)
                .extracting(error ->
                        ((ResponseStatusException) error).getStatusCode().value())
                .isEqualTo(404);
    }

    @Test
    void previewsKeepCanonicalDomainButDisableIndexingAndSitemap() {
        var seo = service("https://notnullpratik.dev/", false);
        assertThat(seo.home().canonicalUrl()).isEqualTo("https://notnullpratik.dev/");
        assertThat(seo.home().robots()).isEqualTo("noindex, follow");
        var crawl = new CrawlController(null, seo, TestProperties.portfolio("", true));
        assertThat(crawl.robots()).doesNotContain("Sitemap:");
        assertThatThrownBy(crawl::sitemap).isInstanceOf(ResponseStatusException.class);
    }

    private SeoService service(String origin, boolean indexing) {
        var properties = TestProperties.portfolio(origin, indexing);
        return new SeoService(properties, new ObjectMapper(), new ArticlePreviewService(properties));
    }
}
