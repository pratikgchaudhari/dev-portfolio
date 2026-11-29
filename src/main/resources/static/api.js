(() => {
    'use strict';

    // Shared fetch settings for the site's own API (see ApiRequestGuard on the server).
    const TIMEOUT_MS = 10000;

    async function request(url, {method = 'GET', body, keepalive = false} = {}) {
        const controller = new AbortController();
        const timeout = setTimeout(() => controller.abort(), TIMEOUT_MS);
        // The custom header marks same-site script requests; browsers cannot add it to cross-site form posts.
        const headers = {'X-Portfolio-Request': '1'};
        if (body !== undefined) headers['Content-Type'] = 'application/json';
        try {
            return await fetch(url, {
                method,
                credentials: 'same-origin',
                cache: 'no-store',
                headers,
                body: body === undefined ? undefined : JSON.stringify(body),
                keepalive,
                signal: controller.signal
            });
        } finally {
            clearTimeout(timeout);
        }
    }

    window.portfolioApi = Object.freeze({request});
})();
