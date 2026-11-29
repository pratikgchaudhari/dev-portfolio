package dev.portfolio;

import java.net.URI;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * All {@code portfolio.*} settings, bound and validated once at startup.
 */
@ConfigurationProperties("portfolio")
public record PortfolioProperties(
        String name,
        String role,
        String bio,
        @DefaultValue("") String siteUrl,
        @DefaultValue("true") boolean indexingEnabled,
        @DefaultValue("content/posts") String contentDir,
        @DefaultValue("6") int postsPerPage,
        @DefaultValue("content/books.json") String booksFile,
        @DefaultValue("classpath:experience.json") String experienceFile,
        Social social) {

    public PortfolioProperties {
        require(name, "portfolio.name");
        require(role, "portfolio.role");
        require(bio, "portfolio.bio");
        siteUrl = validateOrigin(siteUrl == null ? "" : siteUrl);
        if (postsPerPage < 1) {
            throw new IllegalArgumentException("portfolio.posts-per-page must be at least 1");
        }
        if (social == null) {
            throw new IllegalArgumentException("portfolio.social.* must be configured");
        }
    }

    /**
     * Social profiles shown in the page footer and used in structured data.
     */
    public record Social(String x, String xHandle, String github, String linkedin) {
        public Social {
            require(x, "portfolio.social.x");
            require(xHandle, "portfolio.social.x-handle");
            require(github, "portfolio.social.github");
            require(linkedin, "portfolio.social.linkedin");
        }

        public List<String> profileUrls() {
            return List.of(x, github, linkedin);
        }
    }

    /**
     * Normalizes an http(s) origin such as {@code https://example.com/}; blank means "no public origin".
     */
    static String validateOrigin(String value) {
        String trimmed = value.strip();
        if (trimmed.isEmpty()) return "";
        try {
            URI uri = URI.create(trimmed);
            if (!("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()))
                    || uri.getHost() == null
                    || uri.getRawUserInfo() != null
                    || uri.getRawQuery() != null
                    || uri.getRawFragment() != null
                    || !(uri.getRawPath().isEmpty() || uri.getRawPath().equals("/"))) {
                throw new IllegalArgumentException();
            }
            return trimmed.replaceFirst("/$", "");
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException(
                    "SITE_URL must be an http(s) origin without a path, credentials, query, or fragment", exception);
        }
    }

    private static void require(String value, String key) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(key + " must be set");
        }
    }
}
