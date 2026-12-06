package dev.portfolio;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.commonmark.ext.gfm.tables.TablesExtension;
import org.commonmark.node.AbstractVisitor;
import org.commonmark.node.Image;
import org.commonmark.node.Link;
import org.commonmark.node.Node;
import org.commonmark.parser.Parser;
import org.commonmark.renderer.NodeRenderer;
import org.commonmark.renderer.html.HtmlRenderer;
import org.commonmark.renderer.text.TextContentRenderer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Reads published articles from Markdown files. Files are read on every call so edits show up immediately, but each
 * file is only parsed and rendered again when its contents change.
 */
@Service
public class BlogService {
    static final Pattern SLUG = Pattern.compile("[a-z0-9]+(?:-[a-z0-9]+)*");
    static final Pattern SLUG_FILE = Pattern.compile(SLUG.pattern() + "\\.md");
    private static final int WORDS_PER_MINUTE = 200;

    private final Path directory;
    private final Clock clock;
    private final Map<Path, Document> cache = new ConcurrentHashMap<>();
    private final Parser parser =
            Parser.builder().extensions(List.of(TablesExtension.create())).build();
    private final HtmlRenderer renderer = HtmlRenderer.builder()
            .extensions(List.of(TablesExtension.create()))
            .escapeHtml(true)
            .sanitizeUrls(true)
            .attributeProviderFactory(context -> (node, tagName, attributes) -> {
                if (node instanceof Image) {
                    attributes.put("loading", "lazy");
                    attributes.put("decoding", "async");
                }
            })
            .build();
    private final TextContentRenderer textRenderer = TextContentRenderer.builder()
            .extensions(List.of(TablesExtension.create()))
            .nodeRendererFactory(context -> new NodeRenderer() {
                public Set<Class<? extends Node>> getNodeTypes() {
                    return Set.of(Link.class, Image.class);
                }

                public void render(Node node) {
                    // Search link labels and image descriptions, not invisible destinations.
                    for (Node child = node.getFirstChild(); child != null; child = child.getNext()) {
                        context.render(child);
                    }
                }
            })
            .build();

    @Autowired
    public BlogService(PortfolioProperties properties) {
        this(Path.of(properties.contentDir()), Clock.systemUTC());
    }

    BlogService(String directory) {
        this(Path.of(directory), Clock.systemUTC());
    }

    BlogService(Path directory, Clock clock) {
        this.directory = directory;
        this.clock = clock;
    }

    /**
     * Published articles, newest first. Drafts and future-dated posts are excluded (dates compared in UTC).
     *
     * @throws IllegalStateException if the folder is missing or any published file is invalid
     */
    public List<Post> posts() {
        if (!Files.isDirectory(directory)) {
            throw new IllegalStateException("Blog directory missing: " + directory.toAbsolutePath());
        }
        List<Path> files;
        try (var listing = Files.list(directory)) {
            files = listing.filter(file ->
                            SLUG_FILE.matcher(file.getFileName().toString()).matches())
                    .toList();
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read blog directory", e);
        }
        cache.keySet().retainAll(new HashSet<>(files));
        LocalDate today = LocalDate.now(clock);
        return files.stream()
                .map(file -> load(file, today))
                .flatMap(Optional::stream)
                .sorted(Comparator.comparing(Post::date).reversed().thenComparing(Post::slug))
                .toList();
    }

    public Optional<Post> find(String slug) {
        return posts().stream().filter(post -> post.slug().equals(slug)).findFirst();
    }

    /**
     * @throws PostNotFoundException if no published article has this slug
     */
    public Post post(String slug) {
        return find(slug).orElseThrow(() -> new PostNotFoundException(slug));
    }

    public List<Post> search(String query) {
        return ArticleSearch.find(posts(), query);
    }

    /**
     * An article plus its published "Also see" links, resolved against the same snapshot of posts.
     */
    public Article article(String slug) {
        var published = posts();
        Map<String, Post> bySlug = published.stream()
                .collect(Collectors.toMap(Post::slug, Function.identity(), (a, b) -> a, HashMap::new));
        var post = bySlug.get(slug);
        if (post == null) throw new PostNotFoundException(slug);
        // Never read a path from metadata: related slugs only select among published posts.
        var related = post.relatedSlugs().stream()
                .filter(relatedSlug -> !relatedSlug.equals(slug))
                .map(bySlug::get)
                .filter(candidate -> candidate != null)
                .toList();
        return new Article(post, related);
    }

    public record Article(Post post, List<Post> relatedPosts) {}

    /**
     * Parses one article; empty when it is a draft or not yet published.
     *
     * @throws IllegalArgumentException if the front matter is invalid
     */
    Optional<Post> parse(String slug, String source) {
        return Document.parse(slug, source, this).visibleOn(LocalDate.now(clock));
    }

    private Optional<Post> load(Path file, LocalDate today) {
        String fileName = file.getFileName().toString();
        try {
            String source = Files.readString(file);
            var document = cache.get(file);
            if (document == null || !document.source.equals(source)) {
                document = Document.parse(fileName.substring(0, fileName.length() - ".md".length()), source, this);
                cache.put(file, document);
            }
            return document.visibleOn(today);
        } catch (Exception e) {
            throw new IllegalStateException("Invalid blog post: " + fileName, e);
        }
    }

    private Post render(String slug, Map<String, String> meta, LocalDate date, String body) {
        var related = Arrays.stream(meta.getOrDefault("related", "").split(","))
                .map(String::strip)
                .filter(value -> !value.isEmpty())
                .distinct()
                .toList();
        var document = parser.parse(body);
        resolveLocalImages(slug, document);
        int minutes = Math.max(1, (body.split("\\s+").length + WORDS_PER_MINUTE - 1) / WORDS_PER_MINUTE);
        return new Post(
                slug,
                required(meta, "title"),
                date,
                required(meta, "summary"),
                meta.getOrDefault("tag", "Notes"),
                minutes,
                renderer.render(document),
                related,
                textRenderer.render(document));
    }

    /**
     * Points bare image file names ({@code ![Diagram](diagram.png)} or {@code ./diagram.png}) at the article's own
     * folder, {@code content/posts/{slug}/}. Absolute paths and URLs are left unchanged.
     */
    private static void resolveLocalImages(String slug, Node document) {
        document.accept(new AbstractVisitor() {
            @Override
            public void visit(Image image) {
                String destination = image.getDestination();
                String file = destination.startsWith("./") ? destination.substring(2) : destination;
                if (ArticleImages.IMAGE_FILE.matcher(file).matches()) {
                    image.setDestination(ArticleImages.url(slug, file));
                }
                visitChildren(image);
            }
        });
    }

    private static String required(Map<String, String> meta, String key) {
        String value = meta.get(key);
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Missing " + key);
        return value;
    }

    /**
     * A parsed Markdown file. Drafts and scheduled posts are not rendered (or required to be complete) until they
     * become visible; a rendering failure is not cached, so it is reported on every request.
     */
    private static final class Document {
        final String source;
        private final String slug;
        private final Map<String, String> meta;
        private final String body;
        private final LocalDate date;
        private final boolean draft;
        private final BlogService blog;
        private volatile Post post;

        private Document(String source, String slug, Map<String, String> meta, String body, BlogService blog) {
            this.source = source;
            this.slug = slug;
            this.meta = meta;
            this.body = body;
            this.blog = blog;
            this.date = LocalDate.parse(required(meta, "date"));
            this.draft = Boolean.parseBoolean(meta.getOrDefault("draft", "false"));
        }

        static Document parse(String slug, String source, BlogService blog) {
            String normalized = source.replace("\r\n", "\n");
            if (!normalized.startsWith("---\n")) throw new IllegalArgumentException("Front matter required");
            int end = normalized.indexOf("\n---\n", 4);
            if (end < 0) throw new IllegalArgumentException("Closing front matter delimiter required");
            Map<String, String> meta = new HashMap<>();
            for (String line : normalized.substring(4, end).split("\n")) {
                if (line.isBlank() || line.startsWith("#")) continue;
                int colon = line.indexOf(':');
                if (colon < 1) throw new IllegalArgumentException("Use key: value metadata");
                String value = line.substring(colon + 1).strip();
                if (value.length() > 1
                        && ((value.startsWith("\"") && value.endsWith("\""))
                                || (value.startsWith("'") && value.endsWith("'")))) {
                    value = value.substring(1, value.length() - 1);
                }
                meta.put(line.substring(0, colon).strip(), value);
            }
            return new Document(source, slug, meta, normalized.substring(end + 5), blog);
        }

        Optional<Post> visibleOn(LocalDate today) {
            if (draft || date.isAfter(today)) return Optional.empty();
            var rendered = post;
            if (rendered == null) {
                rendered = blog.render(slug, meta, date, body);
                post = rendered;
            }
            return Optional.of(rendered);
        }
    }
}
