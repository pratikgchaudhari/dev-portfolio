# Personal portfolio & Markdown blog

A Java 17 / Spring Boot 3.5 application with Spring MVC, Thymeleaf, CommonMark, and an embedded H2 database for article engagement. Responsive, server-rendered pages; no JavaScript build or separate database server required.

## Run

Install JDK 17+ and Maven 3.6.3+. From this directory:

```sh
mvn spring-boot:run
```

Open http://localhost:8080. Run commands from this project directory so `content/posts` resolves correctly.

```sh
mvn verify          # Java formatting check, all Java tests, and the JAR
java -jar target/portfolio-1.0.0.jar
```

## Development checks

CI runs the same checks before every deployment (see [Deployment pipeline](#deployment-pipeline)). Run them locally before pushing:

```sh
mvn verify                # Spotless format check + Java tests (including content validation) + build
npm ci && npm test        # JavaScript tests (Node.js 18+); npm ci is only needed once
npm run format:check      # Prettier check for JavaScript and CSS
```

Fix formatting with `mvn spotless:apply` (Java, palantir-java-format) and `npm run format` (JavaScript and CSS, Prettier). `.editorconfig` sets the basics for any editor. Thymeleaf templates and the vendored highlight.js and Mermaid are not auto-formatted.

`ContentValidationTests` checks the real `content/` folder and the bundled career timeline: every post filename is a valid slug, every published post parses, every `related:` entry points to an existing article, and every book has a title and an HTTPS link. A broken article therefore fails the build instead of the live site.

## Make it yours

Edit `src/main/resources/application.properties` for your name, role, introduction, and social profiles (`portfolio.social.*`: X, X handle, GitHub, LinkedIn). These are used for the footer links, X card metadata, and structured data. All `portfolio.*` settings are bound and validated at startup by `PortfolioProperties`; a missing or invalid value (for example `POSTS_PER_PAGE=0` or a `SITE_URL` with a path) stops startup with a clear message. Edit the About text in `src/main/resources/templates/home.html` and the career timeline in `src/main/resources/experience.json` (see [About timeline](#about-timeline)). Published articles live in `content/posts`. Colors and layout are in `src/main/resources/static/style.css`. Google Fonts is optional; local sans-serif fonts are used if unavailable.

## Appearance

Use the sun/moon switch in the header to choose light or dark mode. New visitors follow their device's color preference, including changes while the page is open. A manual choice is saved in browser local storage, persists across pages and visits, and syncs between open tabs. If storage is blocked, the switch still works for the current page. Without JavaScript, the site follows the system preference and hides the inactive switch.

Both palettes live in `src/main/resources/static/style.css`; the small `theme.js` script applies the preference before styles load to avoid a flash of the wrong theme. Bookshelf cards, the About timeline, article code blocks, and reactions use the same palette.

## Publish a post

Create `content/posts/my-first-post.md`:

```markdown
---
title: My first post
date: 2026-09-27
summary: A brief description of the article.
tag: Engineering
draft: false
---

Start writing here.

## A section

Markdown supports **bold**, *italics*, links, images, lists, blockquotes, fenced code blocks, and tables.
```

The filename becomes `/blog/my-first-post`. Use lowercase letters, numbers, and hyphens. Metadata uses a deliberately small `key: value` format (not full YAML): one value per line, optionally surrounded by quotes. Title, ISO date, and summary are required. Tag defaults to Notes. Drafts and future-dated posts are hidden, including their detail URLs; dates are compared in UTC. Files are read on every request, so saving a file immediately updates the site; a file is only parsed and rendered again when its contents change, and drafts or future-dated posts are rechecked against the date on every request. Posts sort newest first. An empty folder shows an empty state. Invalid published content reports an explicit server-side error with the filename in the log, and visitors see a styled "Something went wrong" page without internal details. `mvn verify` validates every post, so run it before deployment.

Raw HTML is escaped and unsafe URL schemes are removed by the Markdown renderer. Only rendered Markdown is inserted as HTML; metadata uses escaped template output. Images can be placed in `src/main/resources/static/images` and referenced as `/images/example.png` (rebuild the JAR for new static assets).

### Article images

Put an article's images in a folder named after its slug, next to the Markdown file, and reference them by file name:

```text
content/posts/
├── my-first-post.md
└── my-first-post/
    └── diagram.png
```

```markdown
![Request flow through the cache](diagram.png)
```

A bare file name (or `./diagram.png`) points to the article's own folder and renders as `/images/posts/my-first-post/diagram.png`; that absolute form also works, including for showing another published article's image. Like the Markdown files, images are read from disk, so adding or replacing one needs no rebuild or redeployment. Copy the folder to the server's content directory along with the `.md` file.

Only `.png`, `.jpg`, `.jpeg`, `.gif`, and `.webp` files directly inside a published article's folder are served. Markdown files, other file types, nested folders, and images of drafts or future-dated posts return 404. Responses can be cached for an hour and are then revalidated, so a replaced image shows up within the hour. `mvn verify` checks that every referenced image exists, uses a supported type, and belongs to a published article, and that every folder matches an article.

Fenced code blocks that name a language (for example ` ```java `, ` ```jsx `, ` ```bash `, ` ```yaml `) get syntax highlighting in the browser. Blocks without a language, or with one the highlighter does not know, keep the plain code style; the language is never guessed. The highlighter is [highlight.js](https://highlightjs.org/) 11.11.1 (BSD-3-Clause), served locally from `src/main/resources/static/vendor/highlight/` with its common languages plus `properties` and `dockerfile`. `code-highlight.js` loads it only on articles that contain a tagged code block. Token colors are the `--code-*` variables in `style.css`. Without JavaScript, code remains readable with the plain style.

Fenced ` ```mermaid ` blocks are drawn as diagrams and charts (flowcharts, sequence diagrams, pie and XY charts, and every other [Mermaid](https://mermaid.js.org/) type) in the site's palette, and redrawn when the reader switches between light and dark mode. The library is Mermaid 13.0.0 (MIT; bundled third-party notices in `THIRD_PARTY_NOTICES`), served locally from `src/main/resources/static/vendor/mermaid/`; `diagrams.js` loads it only on articles that contain a Mermaid block. The Content-Security-Policy (`style-src 'self'`) blocks the inline `<style>` elements and `style` attributes in Mermaid's SVG, so `diagrams.js` applies them through the CSSOM instead (constructed stylesheets and `element.style`), which the policy allows; do not insert Mermaid's SVG markup directly. A diagram with a syntax error, a browser without constructable stylesheets, or a page without JavaScript shows the Mermaid source as a plain code block.

## Related articles ("Also see")

Add an optional `related` line inside a post's front matter to link to other articles on this site:

```markdown
related: generics-in-java, concurrent-collections-in-java
```

Use each target's filename without `.md`, separated by commas. A single slug works too. The article shows an **Also see** section beneath its content with each linked article's current title, summary, tag, and reading time. Links open in the same tab and appear in the order you specify. The section supports both light and dark mode and works without JavaScript.

Duplicates, self-links, and references that do not match a published article are omitted, including drafts and future-dated posts. Use slugs rather than full URLs or Markdown links. If no valid related articles remain, the section is hidden. Links are one-way; add a `related` line to the other post for a reciprocal link. Changes take effect on the next request without rebuilding the JAR.

## Reading progress

Each article shows a thin bar along the top of the window that fills as the reader scrolls. It reaches 100% when the last line of the article body is on screen, so the "Also see" section and footer do not count as unread. Short articles that fit on one screen show a full bar. The bar is decorative (hidden from screen readers), is not printed, and stays hidden without JavaScript. It updates once per animation frame and recalculates when the layout changes, for example when images load. The script is `reading-progress.js`; the color is the site's `--blue`.

## Article search

The search field on the Writing page searches all published articles, including their titles, summaries, topics (`tag`), and Markdown text and code. Enter a query and press **Search** or Enter. Searches ignore case, accents, and extra whitespace; every space-separated term must match somewhere in the article. Terms match literally, so programming terms such as `C++` work. Link destinations and Markdown formatting are not indexed.

Title matches rank ahead of topic, summary, and body matches. Equal scores sort by publication date (newest first), then filename. A blank query returns the usual newest-first listing. Search results have the same top/bottom pagination, preserve the query in navigation links, and offer **Clear search** to return to all articles. Starting another search always returns to its first page. No-result searches show a helpful empty state.

Queries can be bookmarked or shared, for example `/blog?q=java+streams`. Search works without JavaScript and reads Markdown changes on each request; it needs no external search service. Queries are limited to 200 characters (longer requests return HTTP 400). Drafts and future posts are excluded before searching and pagination. Search pages emit `noindex, follow`, have their own canonical URLs, and are excluded from the sitemap.

## Article pagination

The Writing page shows six published articles per page, newest first. When there are more articles, matching Previous/Next links and a page indicator appear above and below the list. The top controls stay visible as you scroll. Following a link from either set lands at the top controls on the new page, ready to continue browsing. The article count shows the visible range and total. Page URLs can be bookmarked: `/blog` is the first page, and `/blog?page=2` is the second.

Set `POSTS_PER_PAGE` to a positive integer to change the page size, or edit `portfolio.posts-per-page` in `application.properties`. Drafts and future posts are excluded before pagination. Articles with the same date are ordered by filename. Page numbers below 1 or invalid numbers return HTTP 400; pages beyond the last available page return HTTP 404. An empty blog still has a valid first page with its empty state.

## Deploy

Run the packaged JAR on a Java-compatible host, or build the provided Docker image:

```sh
docker build -t personal-portfolio .
docker run --rm -p 8080:8080 -v portfolio-data:/app/data personal-portfolio
```

For editable content outside the image:

```sh
docker run --rm -p 8080:8080 -v portfolio-data:/app/data -v "$PWD/content/posts:/posts:ro" -e CONTENT_DIR=/posts personal-portfolio
```

`CONTENT_DIR` overrides the post directory. Keep it on persistent storage and back it up (Git works well). No admin UI is needed: publishing means adding a Markdown file to the server's content folder or redeploying the image with updated content. Use your host's HTTPS/reverse proxy and domain configuration for a public launch. Production deployment to the VPS runs from GitHub Actions; see [Deployment pipeline](#deployment-pipeline). The nginx reverse proxy configuration (security headers, rate limits) and how to apply it are in [`deploy/nginx`](deploy/nginx/README.md).

## Search and sharing

The public origin defaults to `https://notnullpratik.dev`. Set `SITE_URL` to override it; use an absolute HTTP(S) origin without a path, query, or fragment. Canonical links and structured-data URLs use this setting, never the incoming Host header. Production indexing is enabled by default:

```sh
SITE_URL=https://notnullpratik.dev INDEXING_ENABLED=true java -jar target/portfolio-1.0.0.jar
```

For a preview or staging deployment, set `INDEXING_ENABLED=false`. Pages then emit `noindex, follow`, and `/sitemap.xml` returns 404. An explicitly empty `SITE_URL` has the same indexing behavior and omits absolute URL metadata. Crawlers can still read preview HTML to see its noindex instruction; robots.txt is not an access-control mechanism.

- Every main page has a description, a canonical URL, and Open Graph/X sharing metadata. Article titles and descriptions come from Markdown metadata. Each article-list page has its own canonical URL; `?page=1` points to `/blog`, and tracking parameters are excluded.
- `/sitemap.xml` lists the home page, bookshelf, all article-list pages, and published articles. It refreshes when Markdown changes and excludes drafts, future posts, API endpoints, and the old `/about` route. `/robots.txt` advertises the sitemap. Modification dates are omitted because filesystem timestamps can change during deployment.
- JSON-LD describes the website, the author's profile and social accounts, article collections, and individual blog posts. Article dates come from the existing `date` field; no modification dates, ratings, or publication times are invented. The author byline links to the About section, and `/about` permanently redirects there.
- Each published article has an automatically generated 1200×630 PNG at `/images/articles/{slug}.png?v={version}`. It shows the title, topic, author, publication date, reading time, and site branding. Open Graph, X cards, and article JSON-LD use this image and article-specific alt text. Titles wrap and shrink to fit; exceptionally long titles are shortened on the card while the full title remains in the page metadata. No extra front-matter fields or image files are needed.
- Preview images refresh when their displayed metadata changes. The image URL includes a content version; responses have ETags and require revalidation. The server keeps up to 128 rendered previews in memory and writes no files. Drafts, future posts, and removed articles return 404, including after a preview has been cached. Preview requests do not set reader cookies or record views. Social platforms may retain their own cached cards; after deploying or editing an article, use the platform’s sharing inspector to request a fresh scrape if needed.
- Home, Writing, search results, and Bookshelf retain the general card at `src/main/resources/static/images/social-card.png`. Regenerate it with `java tools/GenerateSocialCard.java`, or pass a name and domain as two arguments, then rebuild the JAR.
- Article previews use Java2D in headless mode. The Docker image installs Fontconfig and DejaVu fonts. For a bare Linux JRE deployment, install the equivalent packages (on Debian/Ubuntu: `fontconfig fonts-dejavu-core`) and use a JRE with the `java.desktop` module. No browser, display server, external image API, or API key is required. When changing the card design, increment `DESIGN_VERSION` in `ArticlePreviewService` and rebuild so crawlers receive new image URLs.
- Text responses use HTTP compression when supported by the client. Fonts load directly from the document head with preconnect hints. Markdown images retain their alt text and use lazy loading and asynchronous decoding.

After deploying the rebuilt JAR, verify ownership of `notnullpratik.dev` in [Google Search Console](https://search.google.com/search-console), submit `https://notnullpratik.dev/sitemap.xml`, and inspect the home page and an article. Use Google's [Rich Results Test](https://search.google.com/test/rich-results) to validate the deployed structured data. These changes prepare the application; deployment and Search Console submission are separate steps.

Implementation references: Google's [pagination guidance](https://developers.google.com/search/docs/specialty/ecommerce/pagination-and-incremental-page-loading), [sitemap guidance](https://developers.google.com/search/docs/crawling-indexing/sitemaps/build-sitemap), and [article structured-data guidance](https://developers.google.com/search/docs/appearance/structured-data/article).

## Article likes, views, and shares

Each article also has a **Share** button that copies its canonical public URL without tracking parameters or a fragment. A short checkmark animation and “Link copied” confirmation follow a successful copy. Reduced-motion preferences disable the animation. If browser clipboard access is unavailable, the page tries legacy copying, then shows a selected link for manual copying. The button is hidden when JavaScript is unavailable. Sharing copies a link; it does not post to a social account.

The share count records each successful copy through this button, including repeat copies by the same reader. Clipboard failures, merely selecting the manual fallback link, page loads, and copying from the address bar do not count. The total measures link copies, not confirmed social posts or unique people. Recording requires the reader cookie and a successful request to the server; copying still works if tracking fails. Failed tracking requests are not automatically retried, since a lost response may follow a successful save. Counts start at zero when this feature is deployed; earlier shares cannot be recovered.

Run the engagement and clipboard interaction tests with `node --test src/test/js/*.test.cjs` (Node.js 18+). The app itself does not require Node.js.

Each article has a heart button that toggles a reader's like, plus view and share counts. All three totals also appear on the Writing page. A random, HttpOnly, SameSite browser cookie remembers the reader for up to one year; no sign-in is required. Each browser can like an article once and remove that like later. Clearing cookies or using another browser creates a new reader identity, so these are anonymous engagement counts, not verified unique people.

A second engagement row appears when the end of the article enters the viewport, directly above “More articles.” It uses the same like, view, and Share layout as the top row. Space is reserved so revealing it does not move the navigation link. Both rows share live counts and pending actions; revealing the footer never records an extra view. Copy confirmations and manual-copy fallbacks stay beside the button used. The footer row hides when scrolling back up unless it still has keyboard focus, respects reduced motion, and remains hidden without JavaScript or IntersectionObserver support.

A view is recorded when an article is open in a visible browser tab with JavaScript enabled. Reopening or refreshing the same article within 30 minutes does not add another view for that browser. Listing pages, metadata requests, and HEAD requests do not count. Drafts, future posts, and missing articles cannot receive likes, views, or shares. Without JavaScript the article and saved counts remain readable; reactions require JavaScript and cookies.

Counts and likes are stored in `data/engagement.mv.db`, outside the JAR and Markdown files. Keep this directory writable and persistent across deployments. `ENGAGEMENT_DB` changes the database path (for example, `/var/lib/portfolio/engagement`, without a file extension), and `ENGAGEMENT_DB_PASSWORD` optionally sets its password. The Docker commands above retain this data in a named volume. Run one application instance per database file. Stop the application before copying the database for backup; restoring that file restores the counters and reactions. Article filenames identify the counters, so renaming a slug starts a new article's engagement history.

Startup automatically adds the share counter to existing databases, preserving views, likes, and reader state. Repeated startup keeps all totals intact; no manual migration is needed.

The API uses `GET /api/articles/{slug}/stats`, `POST /api/articles/{slug}/views`, `POST /api/articles/{slug}/shares` (no body), and `PUT /api/articles/{slug}/like` with JSON `{"liked": true}` or `{"liked": false}`. Stats responses include `views`, `likes`, `shares`, and `liked`. Writes require the reader cookie and `X-Portfolio-Request: 1`; the browser gets its cookie by opening an article. Like writes are idempotent, while each accepted share request increments the total once. Transactions serialize updates per article. Tests use isolated H2 databases and do not change production counts.

## Site visitors

The footer on the home, Writing, Bookshelf, and article pages shows the number of unique visitors to the site, for example "1,234 visitors". Each browser counts once, ever. It is identified by its own random, HttpOnly, SameSite `portfolio_visitor` cookie, which lasts a year and is refreshed on each visit. This is separate from the article reader cookie. Clearing cookies or using another browser counts as a new visitor, so the total is an anonymous estimate, not verified unique people. No IP addresses or other personal data are stored.

`visitors.js` records the visit with `POST /api/visitors` (no body, `X-Portfolio-Request: 1` required). The response is `{"visitors": total}` and updates the footer. It runs only in a visible tab with JavaScript, so crawlers, link previews, prefetches, HEAD requests, and plain page loads are not counted. After a successful request, the script skips further requests for the rest of the browser session. Without JavaScript, the footer still shows the saved total.

Visitors are stored in the `site_visitors` table (visitor id and first-visit time) in the same `data/engagement` database, and are tracked independently of article views, likes, and shares: recording one never changes the other. Startup creates the table in existing databases without touching article data. Counts start at zero when this feature is deployed.

## Structure

- `src/main/java/dev/portfolio`: controllers, services, and the post model
  - `PortfolioProperties`: all `portfolio.*` settings, validated at startup
  - `BlogService`: reads, caches, and renders Markdown posts
  - `ApiRequestGuard`: rejects cross-site writes to `/api/**`
  - `AnonymousIdCookie`: the shared reader/visitor cookie logic (`ReaderIdentity`, `VisitorIdentity`)
  - `Pagination`: page counts and ranges for the Writing page and sitemap
- `src/main/resources/templates`: shared layout, pages, and error pages (`error/404.html`, `error/5xx.html`)
- `src/main/resources/static`: CSS, scripts (`api.js` holds the shared API request settings), and images
- `src/main/resources/experience.json`: the home-page career timeline
- `content/posts`, `content/books.json`: editable articles and bookshelf
- `src/test/java/dev/portfolio`, `src/test/js`: Java and JavaScript tests

## Bookshelf

Visit `/books` for current and finished reads. Edit `content/books.json` to add a title and its link to `currentlyReading` or `finished`; move a book between arrays when you finish it. Changes appear on the next request without a rebuild. Keep both arrays present, even when empty. Use trusted HTTPS book links.

The initial 23 finished titles and their exact URLs were imported from the public [GitHub profile README](https://github.com/pratikgchaudhari/pratikgchaudhari/blob/main/README.md) on September 27, 2026. This is a local copy, not an automatic GitHub sync. The Nvidia Way was added as the current read.

`BOOKS_FILE` can override the JSON file location. Docker includes it through the existing `COPY content content`; for live updates, mount the file and set `BOOKS_FILE` to its mounted path.

## About timeline

The home-page `#about` section tells the career story in reverse chronological order, from the current Nasdaq role back to education. Edit `src/main/resources/experience.json` to update milestones: each chapter has `dates`, `company`, `title`, and optionally `current` (shows the "Current" badge), `role`, `summary`, `highlights`, and `stack`. Chapters are listed newest first and numbered automatically. The file ships inside the JAR, so rebuild and redeploy after editing; an invalid file stops startup and fails `mvn verify`. `EXPERIENCE_FILE` (for example `file:/srv/experience.json`) can point to another copy. `/about` redirects to the merged section so existing links continue to work. Dates and selected achievements come from the supplied resume. The original PDF and its contact details are not served by the application.

## Deployment pipeline

`.github/workflows/main.yml` runs on every push to `main`, on pull requests, and on demand.

1. **Test and build** (all events): checks JavaScript/CSS formatting, runs the JavaScript tests, then `mvn clean verify` (Java formatting, all Java tests including content validation, and the JAR). Fonts are installed so article-preview tests render as in production.
2. **Deploy** (pushes to `main` and manual runs only, after tests pass): copies the tested JAR to `/opt/notnullpratik-releases`, keeps the running JAR as `app.jar.prev` there, installs the new one, and restarts the service. It then requests `HEALTH_CHECK_URL` (default `http://127.0.0.1:8080/robots.txt`) for up to a minute. If the new version does not respond, the previous JAR is restored and the job fails.

If the app listens elsewhere, set a repository variable named `HEALTH_CHECK_URL`. If that URL cannot be reached even before deploying (for example, no `curl` on the server), the job warns and falls back to checking that the service is active. The script uses only the same two `sudo` commands as before (`install` of the release JAR and `systemctl restart`), so no server permission changes are needed. The Docker build skips tests because CI already runs them.

