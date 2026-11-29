package dev.portfolio;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

@Controller
public class PageController {
    private final BlogService blog;
    private final BooksService books;
    private final ExperienceService experience;
    private final EngagementService engagement;
    private final ReaderIdentity readers;
    private final SeoService seo;
    private final VisitorService visitors;
    private final PortfolioProperties properties;

    public PageController(
            BlogService blog,
            BooksService books,
            ExperienceService experience,
            EngagementService engagement,
            ReaderIdentity readers,
            SeoService seo,
            VisitorService visitors,
            PortfolioProperties properties) {
        this.blog = blog;
        this.books = books;
        this.experience = experience;
        this.engagement = engagement;
        this.readers = readers;
        this.seo = seo;
        this.visitors = visitors;
        this.properties = properties;
    }

    @ModelAttribute
    void profile(Model model) {
        model.addAttribute("name", properties.name());
        model.addAttribute("role", properties.role());
        model.addAttribute("bio", properties.bio());
        model.addAttribute("social", properties.social());
    }

    private void footer(Model model) {
        model.addAttribute("visitorCount", visitors.count());
    }

    @GetMapping("/")
    String home(Model model) {
        model.addAttribute("page", "home");
        model.addAttribute("seo", seo.home());
        model.addAttribute("experience", experience.chapters());
        footer(model);
        return "home";
    }

    @GetMapping("/blog")
    String blog(
            @RequestParam(name = "page", defaultValue = "1") int requestedPage,
            @RequestParam(name = "q", defaultValue = "") String rawQuery,
            Model model) {
        if (requestedPage < 1 || rawQuery.length() > ArticleSearch.MAX_QUERY_LENGTH) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        String query = ArticleSearch.normalizeQuery(rawQuery);
        var posts = blog.search(query);
        var pagination = Pagination.of(posts.size(), properties.postsPerPage(), requestedPage);
        if (!pagination.exists()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        var pagePosts = posts.subList(pagination.from(), pagination.to());
        model.addAttribute("posts", pagePosts);
        model.addAttribute("articleStats", engagement.statsFor(pagePosts));
        model.addAttribute("currentPage", pagination.page());
        model.addAttribute("totalPages", pagination.totalPages());
        model.addAttribute("totalPosts", pagination.totalItems());
        model.addAttribute("firstPost", pagination.firstItem());
        model.addAttribute("lastPost", pagination.to());
        model.addAttribute("query", query);
        model.addAttribute("searching", !query.isEmpty());
        model.addAttribute("maxQueryLength", ArticleSearch.MAX_QUERY_LENGTH);
        model.addAttribute(
                "previousPageUrl",
                pagination.hasPrevious() ? seo.blogPath(requestedPage - 1, query) + "#articles" : null);
        model.addAttribute(
                "nextPageUrl", pagination.hasNext() ? seo.blogPath(requestedPage + 1, query) + "#articles" : null);
        model.addAttribute("page", "blog");
        model.addAttribute(
                "seo",
                query.isEmpty()
                        ? seo.writing(requestedPage, pagination.totalPages(), pagePosts)
                        : seo.search(query, requestedPage));
        footer(model);
        return "blog";
    }

    @GetMapping("/about")
    ResponseEntity<Void> about() {
        return ResponseEntity.status(HttpStatus.MOVED_PERMANENTLY)
                .header("Location", "/#about")
                .build();
    }

    @GetMapping("/books")
    String books(Model model) {
        model.addAttribute("shelf", books.shelf());
        model.addAttribute("page", "books");
        model.addAttribute("seo", seo.books());
        footer(model);
        return "books";
    }

    @GetMapping("/blog/{slug}")
    String post(@PathVariable String slug, Model model, HttpServletRequest request, HttpServletResponse response) {
        var article = blog.article(slug);
        var post = article.post();
        response.setHeader("Cache-Control", "private, no-store");
        var reader = readers.ensure(request, response);
        model.addAttribute("stats", engagement.stats(slug, reader));
        model.addAttribute("post", post);
        model.addAttribute("relatedPosts", article.relatedPosts());
        model.addAttribute("page", "blog");
        model.addAttribute("seo", seo.article(post));
        footer(model);
        return "post";
    }
}
