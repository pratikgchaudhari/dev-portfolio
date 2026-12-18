const {test} = require('node:test');
const assert = require('node:assert/strict');
const {readFileSync} = require('node:fs');
const {join} = require('node:path');
const {runInNewContext} = require('node:vm');

const script = readFileSync(join(__dirname, '../../main/resources/static/diagrams.js'), 'utf8');

// A minimal element: enough of the DOM for the script to lift styles out of Mermaid's SVG.
function element(tag, {style = null, text = '', children = []} = {}) {
    const attributes = new Map(style === null ? [] : [['style', style]]);
    const node = {
        tag,
        textContent: text,
        children,
        parent: null,
        adopted: false,
        style: {cssText: ''},
        hasAttribute: name => attributes.has(name),
        getAttribute: name => attributes.get(name) ?? null,
        removeAttribute: name => attributes.delete(name),
        remove: () => {
            node.parent.children = node.parent.children.filter(child => child !== node);
        },
        descendants: () => node.children.flatMap(child => [child, ...child.descendants()]),
        querySelector: selector => node.querySelectorAll(selector)[0] ?? null,
        querySelectorAll: selector =>
            node
                .descendants()
                .filter(child => (selector === '[style]' ? child.hasAttribute('style') : child.tag === selector))
    };
    children.forEach(child => {
        child.parent = node;
    });
    return node;
}

// Mermaid's output for a diagram, as the fake parser below turns it into elements.
function svgFor(markup) {
    const label = element('text', {style: 'fill: red'});
    return element('svg', {
        style: `max-width: 100px; --source: ${markup}`,
        children: [element('style', {text: `#${markup} .node { fill: blue; }`}), element('g', {children: [label]})]
    });
}

class FakeSheet {
    replaceSync(text) {
        this.text = text;
    }
}

function setup(sources, {className = 'language-mermaid', constructable = true, failOn = null} = {}) {
    const appended = [];
    const created = [];
    const observers = [];
    const root = {dataset: {theme: 'light'}};
    const pres = sources.map(source => {
        const pre = {replacedWith: null, replaceWith: node => (pre.replacedWith = node)};
        return {className, textContent: source, parentElement: pre};
    });
    const document = {
        documentElement: root,
        body: {},
        adoptedStyleSheets: constructable ? [] : undefined,
        querySelectorAll: selector => {
            assert.equal(selector, '.prose pre > code.language-mermaid');
            return className === 'language-mermaid' ? pres : [];
        },
        createElement: tag => {
            const listeners = {};
            const node = {
                tag,
                listeners,
                children: [],
                addEventListener: (name, handler) => {
                    listeners[name] = handler;
                },
                replaceChildren: (...children) => {
                    node.children = children;
                }
            };
            created.push(node);
            return node;
        },
        adoptNode: node => {
            node.adopted = true;
            return node;
        },
        head: {appendChild: node => appended.push(node)}
    };
    const configs = [];
    const mermaid = {
        initialize: config => configs.push(config),
        render: async (id, source) => {
            if (source === failOn) throw new Error('Parse error');
            return {svg: id};
        }
    };
    const window = {};
    const palette = {'--surface': '#fff', '--ink': '#17202c', '--blue': '#264beb'};
    const parses = [];
    const context = {
        document,
        window,
        // Mermaid's markup must be parsed in a separate document, where the page's CSP is not enforced.
        DOMParser: class {
            parseFromString(markup, type) {
                parses.push(type);
                return {body: element('body', {children: [svgFor(markup)]})};
            }
        },
        getComputedStyle: () => ({getPropertyValue: name => palette[name] ?? '', fontFamily: 'DM Sans'}),
        MutationObserver: class {
            constructor(callback) {
                this.callback = callback;
                observers.push(this);
            }
            observe(target, options) {
                this.target = target;
                this.options = options;
            }
        }
    };
    if (constructable) context.CSSStyleSheet = FakeSheet;
    runInNewContext(script, context);

    const settle = () => new Promise(resolve => setImmediate(resolve));
    const load = async () => {
        window.mermaid = mermaid;
        appended[0].listeners.load();
        await settle();
    };
    const switchTheme = async theme => {
        root.dataset.theme = theme;
        observers.forEach(observer => observer.callback());
        await settle();
    };
    return {appended, configs, created, document, observers, parses, pres, load, switchTheme};
}

test('does not load Mermaid when the article has no Mermaid block', () => {
    const {appended} = setup(['graph LR'], {className: 'language-java'});
    assert.equal(appended.length, 0);
});

test('does not load Mermaid when the browser lacks constructable stylesheets', () => {
    const {appended} = setup(['graph LR'], {constructable: false});
    assert.equal(appended.length, 0);
});

test('loads the vendored Mermaid build asynchronously', () => {
    const {appended} = setup(['graph LR']);
    assert.equal(appended.length, 1);
    assert.equal(appended[0].tag, 'script');
    assert.equal(appended[0].src, '/vendor/mermaid/mermaid.min.js');
    assert.equal(appended[0].async, true);
});

test('renders strictly with the site palette and replaces each block with a figure', async () => {
    const {configs, pres, load} = setup(['graph LR', 'pie']);
    await load();
    assert.equal(configs.length, 1);
    assert.equal(configs[0].startOnLoad, false);
    assert.equal(configs[0].securityLevel, 'strict');
    assert.equal(configs[0].theme, 'base');
    assert.equal(configs[0].themeVariables.primaryBorderColor, '#264beb');
    assert.equal(configs[0].themeVariables.darkMode, false);
    pres.forEach(code => {
        const figure = code.parentElement.replacedWith;
        assert.equal(figure.tag, 'figure');
        assert.equal(figure.className, 'diagram');
        assert.equal(figure.children.length, 1);
        assert.equal(figure.children[0].tag, 'svg');
    });
});

test('moves inline styles into the CSSOM so the Content-Security-Policy allows them', async () => {
    const {created, document, parses, pres, load} = setup(['graph LR']);
    await load();
    assert.deepEqual(parses, ['text/html']);
    assert.equal(
        created.some(node => node.tag === 'template'),
        false
    );
    const svg = pres[0].parentElement.replacedWith.children[0];
    assert.equal(svg.adopted, true);
    assert.equal(svg.querySelectorAll('style').length, 0);
    assert.equal(svg.querySelectorAll('[style]').length, 0);
    assert.equal(svg.style.cssText, 'max-width: 100px; --source: mermaid-diagram-1');
    assert.equal(svg.querySelector('text').style.cssText, 'fill: red');
    assert.deepEqual(
        document.adoptedStyleSheets.map(sheet => sheet.text),
        ['#mermaid-diagram-1 .node { fill: blue; }']
    );
});

test('keeps the source of a diagram that fails and still renders the others', async () => {
    const {pres, load} = setup(['broken', 'graph LR'], {failOn: 'broken'});
    await load();
    assert.equal(pres[0].parentElement.replacedWith, null);
    assert.equal(pres[1].parentElement.replacedWith.tag, 'figure');
});

test('redraws in the new palette when the theme changes, replacing the old stylesheets', async () => {
    const {configs, document, observers, pres, load, switchTheme} = setup(['graph LR']);
    await load();
    assert.equal(observers.length, 1);
    assert.deepEqual([...observers[0].options.attributeFilter], ['data-theme']);
    const figure = pres[0].parentElement.replacedWith;

    await switchTheme('dark');
    assert.equal(configs.length, 2);
    assert.equal(configs[1].themeVariables.darkMode, true);
    assert.equal(pres[0].parentElement.replacedWith, figure);
    assert.equal(figure.children[0].style.cssText, 'max-width: 100px; --source: mermaid-diagram-2');
    assert.deepEqual(
        document.adoptedStyleSheets.map(sheet => sheet.text),
        ['#mermaid-diagram-2 .node { fill: blue; }']
    );

    await switchTheme('dark');
    assert.equal(configs.length, 2);
});

test('does nothing if the library loads without defining mermaid', async () => {
    const {appended, pres} = setup(['graph LR']);
    assert.doesNotThrow(() => appended[0].listeners.load());
    await new Promise(resolve => setImmediate(resolve));
    assert.equal(pres[0].parentElement.replacedWith, null);
});
