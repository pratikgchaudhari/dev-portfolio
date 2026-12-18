# AGENTS.md

This file provides guidance to AI coding agents working with code in this repository.

Personal portfolio and Markdown blog for notnullpratik.dev: Java 17, Spring Boot 3.5 (Spring MVC, Thymeleaf, JDBC), CommonMark, an embedded H2 file database, and plain JavaScript/CSS with no front-end build. `README.md` documents each feature's behaviour in detail.

## Commands

Run everything from the repository root: `content/posts` and `content/books.json` are resolved relative to the working directory.

```sh
mvn spring-boot:run                     # http://localhost:8080; engagement data goes to ./data/engagement.mv.db
mvn verify                              # Spotless format check + all Java tests + JAR (what CI runs)
mvn test                                # Java tests only (no format check)
mvn test -Dtest=ArticleImageTests                       # one class
mvn test -Dtest='ArticleImageTests#servesImagesFromThePublishedArticlesFolder'   # one method
mvn spotless:apply                      # format Java (palantir-java-format)

npm ci                                  # once, for the JS tooling below (the site itself needs no Node)
npm test                                # all JS tests (node --test)
node --test src/test/js/share.test.cjs  # one file
node --test --test-name-pattern='keepalive' src/test/js/api.test.cjs   # one test
npm run format / npm run format:check   # Prettier for static JS/CSS and src/test/js
```

To preview without touching the local database, pass overrides: `mvn spring-boot:run '-Dspring-boot.run.arguments=--server.port=8091 --spring.datasource.url=jdbc:h2:mem:preview;DB_CLOSE_DELAY=-1'`. Thymeleaf caches templates, so template edits need a restart; static files are served from `target/classes` (`mvn resources:resources` refreshes them).

CI (`.github/workflows/main.yml`) runs `npm run format:check`, `npm test`, and `mvn clean verify`; all must pass. Thymeleaf templates and `static/vendor/` are not auto-formatted.

## Deployment model (affects where things belong)

- Every push to `main` runs CI and then deploys to the VPS. The deploy copies **only the JAR**; `content/` lives on the server separately and is published by copying files, without a deploy.
- So anything read from `content/` (posts, article images, `books.json`) updates live without a rebuild, but a **new kind of file under `content/` must be copied to the server before** code that needs it is deployed. Data that ships with code goes in `src/main/resources` (e.g. the career timeline, `experience.json`).
- The deploy script swaps the JAR, health-checks it, and rolls back automatically; it uses only two whitelisted `sudo` commands (`install` of the release JAR, `systemctl restart notnullpratik`). Do not add other privileged commands.
- nginx in front of the app is versioned in `deploy/nginx` (mirrors the live server). Its Content-Security-Policy allows only same-origin resources plus Google Fonts: loading anything from a new origin (script, image, embed) requires updating `deploy/nginx/snippets/portfolio-security-headers.conf` and the server. Rate limits there cover `/api/`. Inline styles are blocked too (`style-src 'self'`): `diagrams.js` moves Mermaid's inline SVG styles into the CSSOM, which the policy allows.

## Architecture

**Configuration.** All `portfolio.*` settings bind to the `PortfolioProperties` record, which validates at startup (blank values, `posts-per-page < 1`, a `SITE_URL` with a path all stop startup). Inject it instead of using `@Value`. Env overrides: `SITE_URL`, `INDEXING_ENABLED`, `CONTENT_DIR`, `POSTS_PER_PAGE`, `BOOKS_FILE`, `EXPERIENCE_FILE`, `ENGAGEMENT_DB`, `ENGAGEMENT_DB_PASSWORD`.

**Content.** `BlogService` reads every `content/posts/*.md` file on each call (so edits show immediately) but only re-parses a file when its contents change. Front matter is a deliberately small `key: value` format (not YAML): `title`, `date`, `summary` required; `tag`, `draft`, `related` optional. Drafts and future-dated posts are invisible everywhere, including their URLs, images, previews, and engagement API; visibility is re-evaluated against today's UTC date on every call. Lookups return `Optional`; `post(slug)` throws `PostNotFoundException` (404). Any invalid published file makes `posts()` throw, so `ContentValidationTests` checks the real `content/` folder to catch this in CI.

**Article images.** Stored in `content/posts/<slug>/`, served at `/images/posts/<slug>/<file>` by `ArticleImages` (a Spring resource handler with a resolver that only allows png/jpg/jpeg/gif/webp directly inside a *published* article's folder). Bare names in Markdown (`![x](diagram.png)`) are rewritten to that URL during rendering. `static/images/` holds only site-wide assets.

**Rendering safety.** CommonMark runs with `escapeHtml(true)` and `sanitizeUrls(true)`; only rendered post HTML and pre-escaped JSON-LD (`SeoService.scriptJson`) use `th:utext`. Everything else must use escaped output.

**Engagement (likes/views/shares) and site visitors** are stored in H2 and kept independent of each other (separate tables, cookies, services). `schema.sql` runs on every startup against the existing production database, so changes must be idempotent and non-destructive (`CREATE ... IF NOT EXISTS`, `ADD COLUMN IF NOT EXISTS`). Anonymous identity comes from `AnonymousIdCookie` subclasses (`ReaderIdentity`, `VisitorIdentity`). `EngagementService` serializes writes per article (`MERGE` then `SELECT ... FOR UPDATE`).

**API writes** (`/api/**`, non-GET) must carry `X-Portfolio-Request: 1` and not be `Sec-Fetch-Site: cross-site`; `ApiRequestGuard` (an interceptor) enforces this instead of per-controller checks. On the front end, every API call goes through `static/api.js` (`window.portfolioApi.request`, loaded from the shared `<head>`), which adds the header and a 10-second timeout. Feature scripts must degrade when it is missing (share still copies links; reactions stay disabled).

**SEO and previews.** `SeoService` builds every page's metadata, canonical URLs (from `SITE_URL`, never the Host header), and JSON-LD. `ArticlePreviewService` renders 1200×630 social-card PNGs with Java2D; bump `DESIGN_VERSION` after changing the card layout so crawlers fetch new URLs.

**Templates.** `templates/fragments.html` holds the shared head, header, footer, icons, pagination, and article engagement rows. The home timeline renders from `src/main/resources/experience.json`. Error pages are `templates/error/404.html` and `5xx.html` (no access to normal page model attributes).

**CSS.** Light and dark palettes are custom properties at the top of `style.css`. The dark palette is written twice (manual `[data-theme="dark"]` toggle and the no-JavaScript `prefers-color-scheme` block); `src/test/js/style.test.cjs` fails if they diverge.

## Tests

- Spring Boot tests extend `DatabaseTestSupport` (one shared in-memory H2) and clear the tables they use in `@BeforeEach`. Tests that need posts point `portfolio.content-dir` at a `@TempDir` via `@DynamicPropertySource`; only `ContentValidationTests` reads the real `content/`.
- `ErrorPageTests` uses a real server (`RANDOM_PORT`), because MockMvc does not render Spring Boot error pages.
- Construct `PortfolioProperties` in plain unit tests with `TestProperties.portfolio(siteUrl, indexingEnabled)`.
- JS tests run each script in `node:vm` with hand-built DOM fakes. `src/test/js/support.cjs` `withApi()` prepends `api.js`, as the page loads it first.
