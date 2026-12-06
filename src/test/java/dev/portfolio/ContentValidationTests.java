package dev.portfolio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.DefaultResourceLoader;

/**
 * Validates the real, published content in this repository, so a broken article, bookshelf, or timeline fails the
 * build instead of taking pages down in production.
 */
class ContentValidationTests {
    static final Path POSTS = Path.of("content/posts");
    static final Path BOOKS = Path.of("content/books.json");

    @Test
    void everyMarkdownFileHasAValidSlugSoItIsNotSilentlyIgnored() throws Exception {
        try (var files = Files.list(POSTS)) {
            var invalid = files.map(file -> file.getFileName().toString())
                    .filter(name -> name.endsWith(".md"))
                    .filter(name -> !BlogService.SLUG_FILE.matcher(name).matches())
                    .toList();
            assertThat(invalid)
                    .as("Use lowercase letters, numbers, and hyphens in post filenames")
                    .isEmpty();
        }
    }

    @Test
    void everyPublishedPostParsesAndRenders() {
        assertThatCode(() -> new BlogService(POSTS.toString()).posts()).doesNotThrowAnyException();
        assertThat(new BlogService(POSTS.toString()).posts()).isNotEmpty();
    }

    @Test
    void relatedLinksPointToExistingArticles() throws Exception {
        Set<String> slugs;
        try (var files = Files.list(POSTS)) {
            slugs = files.map(file -> file.getFileName().toString())
                    .filter(name -> BlogService.SLUG_FILE.matcher(name).matches())
                    .map(name -> name.substring(0, name.length() - ".md".length()))
                    .collect(Collectors.toSet());
        }
        var broken = new BlogService(POSTS.toString())
                .posts().stream()
                        .flatMap(post -> post.relatedSlugs().stream()
                                .filter(related -> !slugs.contains(related))
                                .map(related -> post.slug() + " -> " + related))
                        .toList();
        assertThat(broken)
                .as("related: entries must use existing article slugs")
                .isEmpty();
    }

    @Test
    void localArticleImagesExistAndArePublished() {
        var posts = new BlogService(POSTS.toString()).posts();
        Set<String> published = posts.stream().map(Post::slug).collect(Collectors.toSet());
        var image = Pattern.compile("<img src=\"" + ArticleImages.URL_PREFIX + "([^\"/]+)/([^\"/]+)\"");
        var problems = new ArrayList<String>();
        for (var post : posts) {
            var match = image.matcher(post.html());
            while (match.find()) {
                String slug = match.group(1), file = match.group(2);
                String reference = post.slug() + " -> " + ArticleImages.url(slug, file);
                if (!ArticleImages.IMAGE_FILE.matcher(file).matches()) {
                    problems.add(reference + " (use .png, .jpg, .jpeg, .gif, or .webp)");
                } else if (!published.contains(slug)) {
                    problems.add(reference + " (folder of an unpublished or missing article)");
                } else if (!Files.isRegularFile(POSTS.resolve(slug).resolve(file))) {
                    problems.add(reference + " (missing content/posts/" + slug + "/" + file + ")");
                }
            }
        }
        assertThat(problems).as("article images").isEmpty();
    }

    @Test
    void imageFoldersBelongToArticlesAndContainOnlyServableImages() throws Exception {
        var problems = new ArrayList<String>();
        try (var folders = Files.list(POSTS)) {
            for (var folder : folders.filter(Files::isDirectory).toList()) {
                String slug = folder.getFileName().toString();
                if (!Files.isRegularFile(POSTS.resolve(slug + ".md"))) {
                    problems.add(slug + "/ has no matching " + slug + ".md");
                }
                try (var files = Files.list(folder)) {
                    files.map(file -> file.getFileName().toString())
                            .filter(name ->
                                    !ArticleImages.IMAGE_FILE.matcher(name).matches())
                            .forEach(name -> problems.add(slug + "/" + name + " will not be served"));
                }
            }
        }
        assertThat(problems).as("content/posts image folders").isEmpty();
    }

    @Test
    void bookshelfHasBothListsAndHttpsLinks() throws Exception {
        var shelf = new ObjectMapper().readValue(BOOKS.toFile(), BooksService.Shelf.class);
        assertThat(shelf.currentlyReading()).isNotNull();
        assertThat(shelf.finished()).isNotNull();
        for (var book : concat(shelf.currentlyReading(), shelf.finished())) {
            assertThat(book.title()).as("book title").isNotBlank();
            assertThat(URI.create(book.url()).getScheme())
                    .as("link for " + book.title())
                    .isEqualTo("https");
        }
    }

    @Test
    void careerTimelineLoads() {
        var experience = new ExperienceService(
                new ObjectMapper(), new DefaultResourceLoader(), TestProperties.portfolio("", false));
        assertThat(experience.chapters()).isNotEmpty();
        assertThat(experience.chapters().stream().filter(ExperienceService.Chapter::current))
                .as("at most one current role")
                .hasSizeLessThanOrEqualTo(1);
    }

    private static <T> List<T> concat(List<T> first, List<T> second) {
        return Stream.concat(first.stream(), second.stream()).toList();
    }
}
