package dev.portfolio;

/**
 * Builds {@link PortfolioProperties} for tests that construct services without Spring.
 */
final class TestProperties {
    private TestProperties() {}

    static PortfolioProperties portfolio(String siteUrl, boolean indexingEnabled) {
        return new PortfolioProperties(
                "Pratik Chaudhari",
                "Senior Software Engineer",
                "Test bio",
                siteUrl,
                indexingEnabled,
                "content/posts",
                6,
                "content/books.json",
                "classpath:experience.json",
                social());
    }

    static PortfolioProperties.Social social() {
        return new PortfolioProperties.Social(
                "https://x.com/pratikc_89",
                "@pratikc_89",
                "https://github.com/pratikgchaudhari",
                "https://www.linkedin.com/in/pratik-chaudhari-71ba37a1/");
    }
}
