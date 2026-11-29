const {test} = require('node:test');
const assert = require('node:assert/strict');
const {readFileSync} = require('node:fs');
const {join} = require('node:path');
const {runInNewContext} = require('node:vm');

const source = name => readFileSync(join(__dirname, `../../main/resources/static/${name}`), 'utf8');

function setup({response = {ok: true}, fail} = {}) {
    const calls = [];
    const timers = new Map();
    let nextTimer = 0;
    const window = {};
    runInNewContext(source('api.js'), {
        window,
        AbortController,
        setTimeout: (callback, delay) => {
            const id = ++nextTimer;
            timers.set(id, {callback, delay});
            return id;
        },
        clearTimeout: id => timers.delete(id),
        fetch: async (url, options) => {
            calls.push({url, options});
            if (fail) throw fail;
            return response;
        }
    });
    return {api: window.portfolioApi, calls, timers};
}

test('sends same-origin, uncached requests with the guard header', async () => {
    const {api, calls} = setup();
    await api.request('/api/visitors', {method: 'POST'});
    const {url, options} = calls[0];
    assert.equal(url, '/api/visitors');
    assert.equal(options.method, 'POST');
    assert.equal(options.credentials, 'same-origin');
    assert.equal(options.cache, 'no-store');
    assert.equal(options.keepalive, false);
    assert.equal(options.body, undefined);
    assert.deepEqual({...options.headers}, {'X-Portfolio-Request': '1'});
});

test('defaults to GET and serialises JSON bodies with a content type', async () => {
    const {api, calls} = setup();
    await api.request('/api/articles/a/stats');
    assert.equal(calls[0].options.method, 'GET');
    await api.request('/api/articles/a/like', {method: 'PUT', body: {liked: true}});
    assert.equal(calls[1].options.body, '{"liked":true}');
    assert.equal(calls[1].options.headers['Content-Type'], 'application/json');
});

test('passes keepalive through for requests that may outlive the page', async () => {
    const {api, calls} = setup();
    await api.request('/api/articles/a/shares', {method: 'POST', keepalive: true});
    assert.equal(calls[0].options.keepalive, true);
});

test('aborts after ten seconds and clears the timer once settled', async () => {
    const {api, calls, timers} = setup();
    const pending = api.request('/api/visitors', {method: 'POST'});
    const [{callback, delay}] = [...timers.values()];
    assert.equal(delay, 10000);
    callback();
    assert.equal(calls[0].options.signal.aborted, true);
    await pending;
    assert.equal(timers.size, 0);
});

test('returns the response as-is and clears the timer when fetch fails', async () => {
    const ok = setup({response: {ok: false, status: 400}});
    assert.equal((await ok.api.request('/x')).status, 400);
    const failed = setup({fail: new Error('offline')});
    await assert.rejects(failed.api.request('/x'), /offline/);
    assert.equal(failed.timers.size, 0);
});

test('the helper is read-only', () => {
    const {api} = setup();
    assert.equal(Object.isFrozen(api), true);
});

test('scripts that need the API do nothing when it failed to load', async () => {
    const requests = [];
    const fetch = async url => {
        requests.push(url);
        return {ok: true, json: async () => ({})};
    };
    const document = {
        visibilityState: 'visible',
        querySelector: () => ({textContent: '', hidden: true}),
        querySelectorAll: () => [
            {
                dataset: {api: '/api/articles/a'},
                querySelector: () => ({
                    textContent: '',
                    disabled: true,
                    setAttribute() {},
                    getAttribute() {},
                    addEventListener() {},
                    classList: {add() {}, remove() {}}
                })
            }
        ],
        addEventListener() {}
    };
    runInNewContext(source('visitors.js'), {document, window: {}, fetch, sessionStorage: {getItem: () => null}});
    runInNewContext(source('engagement.js'), {document, window: {addEventListener() {}}, fetch});
    await new Promise(resolve => setImmediate(resolve));
    assert.deepEqual(requests, []);
});
