package dev.portfolio;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

@Service
public class SeoService {
    private final String origin;
    private final boolean indexingEnabled;
    private final String name;
    private final String role;
    private final List<String> profileUrls;
    private final ObjectMapper json;
    private final ArticlePreviewService previews;

    public SeoService(PortfolioProperties properties, ObjectMapper json, ArticlePreviewService previews) {
        this.origin = properties.siteUrl();
        this.indexingEnabled = properties.indexingEnabled();
        this.name = properties.name();
        this.role = properties.role();
        this.profileUrls = properties.social().profileUrls();
        this.json = json;
        this.previews = previews;
    }

    public boolean isIndexable() {
        return indexingEnabled && !origin.isEmpty();
    }

    public String absoluteUrl(String path) {
        return origin.isEmpty() ? null : origin + path;
    }

    public String blogPath(int page) {
        return page == 1 ? "/blog" : "/blog?page=" + page;
    }

    public String blogPath(int page, String query) {
        if (query.isEmpty()) return blogPath(page);
        return "/blog?q=" + URLEncoder.encode(query, StandardCharsets.UTF_8) + (page > 1 ? "&page=" + page : "");
    }

    public Metadata search(String query, int currentPage) {
        String title = "Search: " + query + (currentPage > 1 ? " — Page " + currentPage : "") + " — " + name;
        return new Metadata(
                title,
                "Search results for “" + query + "” in " + name + "'s articles.",
                absoluteUrl(blogPath(currentPage, query)),
                "noindex, follow",
                "website",
                absoluteUrl("/images/social-card.png"),
                defaultImageAlt(),
                absoluteUrl("/#about"),
                null,
                null);
    }

    public Metadata home() {
        String title = name + " — " + role;
        String description = "Meet " + name + ", a full-stack software engineer in Mumbai. "
                + "Explore a career from education to capital markets, plus articles on Java, Spring Boot, and the web.";
        var profile = page("ProfilePage", "/", title, description);
        profile.put("mainEntity", person());
        return metadata(title, description, "/", "website", null, profile);
    }

    public Metadata writing(int currentPage, int totalPages, List<Post> posts) {
        String title = (currentPage > 1 ? "Writing — Page " + currentPage : "Writing") + " — " + name;
        String description = "Explore the details behind the code with " + name
                + ": Java internals, Spring Boot, React, Vue.js, and Linux, explained with practical examples."
                + (currentPage > 1 ? " Page " + currentPage + " of " + totalPages + "." : "");
        var collection = page("CollectionPage", blogPath(currentPage), title, description);
        var entries = new ArrayList<Map<String, Object>>();
        for (int i = 0; i < posts.size(); i++) {
            Post post = posts.get(i);
            entries.add(object(
                    "@type",
                    "ListItem",
                    "position",
                    i + 1,
                    "name",
                    post.title(),
                    "url",
                    absoluteUrl("/blog/" + post.slug())));
        }
        collection.put("mainEntity", object("@type", "ItemList", "itemListElement", entries));
        return metadata(title, description, blogPath(currentPage), "website", null, collection);
    }

    public Metadata books() {
        String title = "Bookshelf — " + name;
        String description = "From software internals to stories behind tech companies: browse " + name
                + "'s current reads and finished books on software, business, and fiction.";
        return metadata(
                title, description, "/books", "website", null, page("CollectionPage", "/books", title, description));
    }

    public Metadata article(Post post) {
        String path = "/blog/" + post.slug();
        var article = page("BlogPosting", path, post.title(), post.summary());
        article.put("headline", post.title());
        article.put("datePublished", post.date().toString());
        article.put("articleSection", post.tag());
        article.put("author", person());
        article.put("mainEntityOfPage", absoluteUrl(path));
        String imagePath = previews.path(post);
        article.put(
                "image",
                object(
                        "@type",
                        "ImageObject",
                        "url",
                        absoluteUrl(imagePath),
                        "width",
                        ArticlePreviewService.WIDTH,
                        "height",
                        ArticlePreviewService.HEIGHT,
                        "caption",
                        previews.alt(post)));
        return metadata(
                post.title() + " — " + name,
                post.summary(),
                path,
                "article",
                post.date(),
                article,
                imagePath,
                previews.alt(post));
    }

    private Metadata metadata(
            String title, String description, String path, String type, LocalDate published, Map<String, Object> page) {
        return metadata(title, description, path, type, published, page, "/images/social-card.png", defaultImageAlt());
    }

    private String defaultImageAlt() {
        return name + " — Building software. Always asking why.";
    }

    private Metadata metadata(
            String title,
            String description,
            String path,
            String type,
            LocalDate published,
            Map<String, Object> page,
            String imagePath,
            String imageAlt) {
        String data = null;
        if (!origin.isEmpty()) {
            var website = object(
                    "@type",
                    "WebSite",
                    "@id",
                    absoluteUrl("/#website"),
                    "url",
                    absoluteUrl("/"),
                    "name",
                    name,
                    "inLanguage",
                    "en");
            data = scriptJson(object("@context", "https://schema.org", "@graph", List.of(website, page)));
        }
        return new Metadata(
                title,
                description,
                absoluteUrl(path),
                isIndexable() ? "index, follow, max-image-preview:large" : "noindex, follow",
                type,
                absoluteUrl(imagePath),
                imageAlt,
                absoluteUrl("/#about"),
                published,
                data);
    }

    private Map<String, Object> page(String type, String path, String title, String description) {
        var page = object(
                "@type",
                type,
                "@id",
                absoluteUrl(path + "#webpage"),
                "url",
                absoluteUrl(path),
                "name",
                title,
                "description",
                description,
                "inLanguage",
                "en");
        page.put("isPartOf", object("@id", absoluteUrl("/#website")));
        return page;
    }

    private Map<String, Object> person() {
        return object(
                "@type",
                "Person",
                "@id",
                absoluteUrl("/#person"),
                "name",
                name,
                "url",
                absoluteUrl("/#about"),
                "jobTitle",
                role,
                "sameAs",
                profileUrls);
    }

    private String scriptJson(Object value) {
        try {
            // Script text needs JSON escapes: metadata must never terminate the script element.
            return json.writeValueAsString(value)
                    .replace("<", "\\u003c")
                    .replace(">", "\\u003e")
                    .replace("&", "\\u0026")
                    .replace("\u2028", "\\u2028")
                    .replace("\u2029", "\\u2029");
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Cannot serialize SEO metadata", exception);
        }
    }

    private static Map<String, Object> object(Object... pairs) {
        var result = new LinkedHashMap<String, Object>();
        for (int i = 0; i < pairs.length; i += 2) result.put((String) pairs[i], pairs[i + 1]);
        return result;
    }

    public record Metadata(
            String title,
            String description,
            String canonicalUrl,
            String robots,
            String type,
            String imageUrl,
            String imageAlt,
            String authorUrl,
            LocalDate published,
            String structuredData) {}
}
