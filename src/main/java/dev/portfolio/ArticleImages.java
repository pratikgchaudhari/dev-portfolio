package dev.portfolio;

import jakarta.servlet.http.HttpServletRequest;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;
import org.springframework.web.servlet.resource.ResourceResolverChain;

/**
 * Serves article images from the content folder, so publishing an article with images needs no code deployment.
 *
 * <p>{@code /images/posts/{slug}/{file}} is served from {@code content/posts/{slug}/{file}}. Only image files directly
 * inside the folder of a published article are served: Markdown sources, nested paths, other file types, and images of
 * drafts or future-dated posts return 404.
 */
@Configuration
class ArticleImages implements WebMvcConfigurer {
    static final String URL_PREFIX = "/images/posts/";
    /** A plain file name with an image extension: no folders, no leading dot. */
    static final Pattern IMAGE_FILE = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]*\\.(?i:png|jpe?g|gif|webp)");

    private static final Duration MAX_AGE = Duration.ofHours(1);
    private final BlogService blog;
    private final Path directory;

    ArticleImages(BlogService blog, PortfolioProperties properties) {
        this.blog = blog;
        this.directory = Path.of(properties.contentDir()).toAbsolutePath().normalize();
    }

    /** The public URL of an image stored in an article's folder. */
    static String url(String slug, String file) {
        return URL_PREFIX + slug + "/" + file;
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        String location = directory.toUri().toString();
        registry.addResourceHandler(URL_PREFIX + "**")
                .addResourceLocations(location.endsWith("/") ? location : location + "/")
                // Images can be replaced in place, so browsers revalidate (Last-Modified) after an hour.
                .setCacheControl(CacheControl.maxAge(MAX_AGE).cachePublic())
                .resourceChain(false)
                .addResolver(new PublishedArticleImageResolver(blog));
    }

    /** Allows only {@code {published-slug}/{image-file}} before the standard, traversal-safe file lookup. */
    static final class PublishedArticleImageResolver extends PathResourceResolver {
        private final BlogService blog;

        PublishedArticleImageResolver(BlogService blog) {
            this.blog = blog;
        }

        @Override
        protected Resource resolveResourceInternal(
                HttpServletRequest request,
                String requestPath,
                List<? extends Resource> locations,
                ResourceResolverChain chain) {
            String[] parts = requestPath.split("/", -1);
            if (parts.length != 2
                    || !BlogService.SLUG.matcher(parts[0]).matches()
                    || !IMAGE_FILE.matcher(parts[1]).matches()
                    || blog.find(parts[0]).isEmpty()) {
                return null;
            }
            return super.resolveResourceInternal(request, requestPath, locations, chain);
        }
    }
}
