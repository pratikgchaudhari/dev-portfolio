# nginx configuration for notnullpratik.dev

These files harden the nginx reverse proxy in front of the app:

| File | Install as | What it does |
|---|---|---|
| `conf.d/portfolio.conf` | `/etc/nginx/conf.d/portfolio.conf` | Hides the nginx version; defines the rate limits |
| `snippets/portfolio-security-headers.conf` | `/etc/nginx/snippets/portfolio-security-headers.conf` | HSTS, Content-Security-Policy, clickjacking, MIME-sniffing, referrer, and permissions headers |
| `snippets/portfolio-app.conf` | `/etc/nginx/snippets/portfolio-app.conf` | Proxies to the app with rate limits and a 1 KB body limit on `/api/` |
| `sites-available/notnullpratik.dev` | `/etc/nginx/sites-available/notnullpratik.dev` | The live site file (Certbot-managed), updated to use the snippets, redirect `www` to the apex, and refuse unknown host names |

## Limits

- **API writes** (`POST`/`PUT` to `/api/`: views, likes, shares, visitor count): 10 a minute per IP, with bursts of 20. Reading an article sends one or two, so people are never affected, but scripts can no longer inflate the counters or fill the database. Reads such as `GET /api/.../stats` are not limited by this rule.
- **All requests**: 10 a second per IP, with bursts of 40. A page load is about a dozen requests.
- Over the limit, nginx answers `429 Too Many Requests` and logs a warning in the error log.
- `/api/` request bodies over 1 KB get `413`; the largest real one is `{"liked": false}`.

## Apply

On the server:

```sh
# 1. Back up the current configuration.
sudo cp -a /etc/nginx /etc/nginx.backup-$(date +%F)

# 2. Copy the files from this folder (for example after scp-ing deploy/nginx to ~/nginx).
sudo cp ~/nginx/conf.d/portfolio.conf /etc/nginx/conf.d/
sudo cp ~/nginx/snippets/portfolio-*.conf /etc/nginx/snippets/
```

3. Replace the site file with the updated one. It is the live file with these changes; the Certbot certificate lines are unchanged, so renewals work as before:
   - `upstream portfolio_app` (with connection reuse) replaces the hard-coded `proxy_pass http://127.0.0.1:8080`.
   - The `location /` block is replaced by the two snippet includes (headers, limits, proxy).
   - `www.notnullpratik.dev` gets its own HTTPS server that redirects to `https://notnullpratik.dev`, and plain-HTTP `www` redirects there directly.
   - A catch-all HTTPS server refuses connections for any other host name (`ssl_reject_handshake`).

```sh
sudo cp ~/nginx/sites-available/notnullpratik.dev /etc/nginx/sites-available/notnullpratik.dev
```

```sh
# 4. Check the configuration. Do not reload if this reports an error.
sudo nginx -t

# 5. Apply without dropping connections.
sudo systemctl reload nginx
```

Common `nginx -t` errors:

- `"server_tokens" directive is duplicate`: `nginx.conf` already sets it; delete the line from `conf.d/portfolio.conf`.
- `duplicate location "/"`: the old `location /` block is still in the site file.
- `a duplicate default server for 0.0.0.0:443`: another site file (often `sites-enabled/default`) already has `listen 443 ... default_server`; delete the catch-all `server { ... ssl_reject_handshake on; }` block from this file.
- `host not found in upstream "portfolio_app"`: the `upstream` block is missing from the site file.

## Verify

From any computer:

```sh
curl -sI https://notnullpratik.dev/ | grep -iE 'server|strict-transport|content-security|x-frame|x-content-type|referrer|permissions|cross-origin'
```

Also check the redirects and the catch-all:

```sh
curl -sI https://www.notnullpratik.dev/blog | grep -i location    # https://notnullpratik.dev/blog
curl -sI http://www.notnullpratik.dev/ | grep -i location        # https://notnullpratik.dev/
curl -skI --resolve example.com:443:$(dig +short notnullpratik.dev | head -1) https://example.com/   # connection refused (handshake error)
```

For the first command, expect `Server: nginx` without a version and the seven security headers (`Strict-Transport-Security`, `Content-Security-Policy`, `X-Frame-Options`, `X-Content-Type-Options`, `Referrer-Policy`, `Permissions-Policy`, `Cross-Origin-Opener-Policy`). Then open the site, an article with code, and an article with an image, and check that fonts, highlighting, likes, Share, and the theme switch work. The browser console should show no `Content-Security-Policy` errors.

To see the rate limit (this adds about 25 visitors to the count):

```sh
for i in $(seq 25); do curl -s -o /dev/null -w '%{http_code} ' -X POST -H 'X-Portfolio-Request: 1' https://notnullpratik.dev/api/visitors; done; echo
```

About the first 20 return `200` (fewer if this IP sent API writes in the last few minutes), then `429`.

## Roll back

Put back the backed-up site file (use your site file's name and the backup date) and remove the new files:

```sh
sudo cp /etc/nginx.backup-YYYY-MM-DD/sites-available/notnullpratik.dev /etc/nginx/sites-available/
sudo rm /etc/nginx/conf.d/portfolio.conf /etc/nginx/snippets/portfolio-*.conf
sudo nginx -t && sudo systemctl reload nginx
```

## Changing the policy

If the site starts loading something new from another origin (an analytics script, a video embed, an external image in an article), add that origin to the matching directive in `portfolio-security-headers.conf` (`script-src`, `frame-src`, `img-src`, ...), or the browser will block it. HSTS is cached by browsers for a year: only add `includeSubDomains` once every subdomain serves HTTPS.
