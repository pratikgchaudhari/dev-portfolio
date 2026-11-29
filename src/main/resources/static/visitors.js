(() => {
    'use strict';

    // Counts this browser once as a site visitor; separate from article views, likes, and shares.
    const output = document.querySelector('[data-visitor-count]');
    const sessionKey = 'portfolio-visitor-recorded';
    let requested = false;

    function recordedThisSession() {
        try {
            return sessionStorage.getItem(sessionKey) === '1';
        } catch (_) {
            return false;
        }
    }

    function rememberRecorded() {
        try {
            sessionStorage.setItem(sessionKey, '1');
        } catch (_) {
            // Without storage, the next page simply records again; the server still counts once.
        }
    }

    function render(count) {
        if (!output || !Number.isSafeInteger(count) || count < 0) return;
        output.textContent = `${count.toLocaleString('en-US')} ${count === 1 ? 'visitor' : 'visitors'}`;
    }

    async function record() {
        // Hidden or prefetched tabs count only once the visitor actually opens them.
        if (requested || document.visibilityState !== 'visible' || recordedThisSession()) return;
        requested = true;
        try {
            const response = await fetch('/api/visitors', {
                method: 'POST',
                credentials: 'same-origin',
                cache: 'no-store',
                headers: {'X-Portfolio-Request': '1'}
            });
            if (!response.ok) return;
            const body = await response.json();
            rememberRecorded();
            render(body.visitors);
        } catch (_) {
            // Counting is best-effort; the page works the same without it.
        }
    }

    document.addEventListener('visibilitychange', record);
    record();
})();
