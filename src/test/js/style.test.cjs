const {test} = require('node:test');
const assert = require('node:assert/strict');
const {readFileSync} = require('node:fs');
const {join} = require('node:path');

const css = readFileSync(join(__dirname, '../../main/resources/static/style.css'), 'utf8');

// Returns the declarations inside the first `selector { ... }` block, as a sorted name→value map.
function declarations(selector) {
    const start = css.indexOf(`${selector} {`);
    assert.notEqual(start, -1, `${selector} block is missing`);
    const body = css.slice(css.indexOf('{', start) + 1, css.indexOf('}', start));
    return Object.fromEntries(
        body
            .split(';')
            .map(line => line.replace(/\/\*.*?\*\//gs, '').trim())
            .filter(Boolean)
            .map(line => [line.slice(0, line.indexOf(':')).trim(), line.slice(line.indexOf(':') + 1).trim()])
            .sort(([a], [b]) => a.localeCompare(b))
    );
}

test('the dark palette is identical for the manual switch and the no-JavaScript system preference', () => {
    // CSS cannot share one block between an attribute selector and a media query, so the palette is written twice.
    const manual = declarations(':root[data-theme="dark"]');
    const system = declarations(':root:not([data-theme])');
    assert.ok(Object.keys(manual).length > 10);
    assert.deepEqual(system, manual);
});

test('every color token the dark palette overrides exists in the light palette', () => {
    const light = declarations(':root');
    const dark = declarations(':root[data-theme="dark"]');
    const missing = Object.keys(dark).filter(name => name.startsWith('--') && !(name in light));
    assert.deepEqual(missing, []);
});
