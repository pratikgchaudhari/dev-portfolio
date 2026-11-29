const {test} = require('node:test');
const assert = require('node:assert/strict');
const {readFileSync} = require('node:fs');
const {join} = require('node:path');
const {runInNewContext} = require('node:vm');
const {withApi} = require('./support.cjs');

const script = readFileSync(join(__dirname, '../../main/resources/static/visitors.js'), 'utf8');
const flush = () => new Promise(resolve => setImmediate(resolve));

function setup({
    visibility = 'visible',
    response = {ok: true, json: async () => ({visitors: 1234})},
    storage = new Map(),
    storageBlocked = false,
    withOutput = true
} = {}) {
    const output = {textContent: '1,233 visitors'};
    const requests = [];
    const listeners = {};
    const document = {
        visibilityState: visibility,
        querySelector: selector => (selector === '[data-visitor-count]' && withOutput ? output : null),
        addEventListener: (name, handler) => {
            listeners[name] = handler;
        }
    };
    const sessionStorage = {
        getItem: key => {
            if (storageBlocked) throw new Error('blocked');
            return storage.has(key) ? storage.get(key) : null;
        },
        setItem: (key, value) => {
            if (storageBlocked) throw new Error('blocked');
            storage.set(key, value);
        }
    };
    const fetch = async (url, options) => {
        requests.push({url, options});
        if (response instanceof Error) throw response;
        return response;
    };
    runInNewContext(withApi(script), {
        document,
        sessionStorage,
        fetch,
        Number,
        window: {},
        AbortController,
        setTimeout,
        clearTimeout
    });
    return {output, requests, listeners, storage, document};
}

test('records a visible visit once and shows the returned total', async () => {
    const {output, requests, storage} = setup();
    await flush();
    assert.equal(requests.length, 1);
    assert.equal(requests[0].url, '/api/visitors');
    assert.equal(requests[0].options.method, 'POST');
    assert.equal(requests[0].options.credentials, 'same-origin');
    assert.equal(requests[0].options.headers['X-Portfolio-Request'], '1');
    assert.equal(output.textContent, '1,234 visitors');
    assert.equal(storage.get('portfolio-visitor-recorded'), '1');
});

test('uses the singular for the first visitor', async () => {
    const {output} = setup({response: {ok: true, json: async () => ({visitors: 1})}});
    await flush();
    assert.equal(output.textContent, '1 visitor');
});

test('skips the request on later pages in the same session', async () => {
    const {requests, output} = setup({storage: new Map([['portfolio-visitor-recorded', '1']])});
    await flush();
    assert.equal(requests.length, 0);
    assert.equal(output.textContent, '1,233 visitors');
});

test('waits until a hidden or prefetched tab becomes visible', async () => {
    const {requests, listeners, document} = setup({visibility: 'hidden'});
    await flush();
    assert.equal(requests.length, 0);
    document.visibilityState = 'visible';
    listeners.visibilitychange();
    listeners.visibilitychange();
    await flush();
    assert.equal(requests.length, 1);
});

test('keeps the server-rendered count when recording fails', async () => {
    const failed = setup({response: {ok: false}});
    await flush();
    assert.equal(failed.output.textContent, '1,233 visitors');
    assert.equal(failed.storage.size, 0);

    const offline = setup({response: new Error('offline')});
    await flush();
    assert.equal(offline.output.textContent, '1,233 visitors');
    assert.equal(offline.storage.size, 0);
});

test('ignores malformed responses', async () => {
    const {output} = setup({response: {ok: true, json: async () => ({visitors: 'many'})}});
    await flush();
    assert.equal(output.textContent, '1,233 visitors');
});

test('still records when session storage is blocked', async () => {
    const {requests, output} = setup({storageBlocked: true});
    await flush();
    assert.equal(requests.length, 1);
    assert.equal(output.textContent, '1,234 visitors');
});

test('records even if the footer count is missing', async () => {
    const {requests} = setup({withOutput: false});
    await flush();
    assert.equal(requests.length, 1);
});
