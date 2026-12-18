(() => {
    'use strict';

    // Progressive enhancement: without JavaScript, or if a diagram fails to render, its Mermaid source
    // stays visible as a plain code block.
    const blocks = Array.from(document.querySelectorAll('.prose pre > code.language-mermaid'));
    if (blocks.length === 0) return;

    // The site's Content-Security-Policy (style-src 'self') blocks the inline <style> elements and style
    // attributes in Mermaid's SVG. Styles applied through the CSSOM are allowed, so they are moved there;
    // browsers without constructable stylesheets keep the source.
    if (
        typeof CSSStyleSheet !== 'function' ||
        !('replaceSync' in CSSStyleSheet.prototype) ||
        !Array.isArray(document.adoptedStyleSheets)
    ) {
        return;
    }

    const root = document.documentElement;
    const diagrams = blocks.map(code => ({
        pre: code.parentElement,
        source: code.textContent,
        figure: null,
        sheets: []
    }));
    let sequence = 0;
    let renderedTheme = null;
    let rendering = Promise.resolve();

    // Diagrams use the site's palette, so they follow the light and dark themes.
    function themeVariables() {
        const style = getComputedStyle(root);
        const color = (name, fallback) => style.getPropertyValue(name).trim() || fallback;
        const surface = color('--surface', '#fff');
        const ink = color('--ink', '#17202c');
        const line = color('--line', '#dde3eb');
        const series = ['--blue', '--teal', '--amber', '--heart', '--muted'].map(name => color(name, ink));
        return {
            darkMode: root.dataset.theme === 'dark',
            fontFamily: getComputedStyle(document.body).fontFamily,
            background: surface,
            primaryColor: color('--blue-tint', '#eef2ff'),
            primaryBorderColor: color('--blue', '#264beb'),
            primaryTextColor: ink,
            secondaryColor: color('--teal-tint', '#edf6f6'),
            secondaryBorderColor: color('--teal', '#226e73'),
            secondaryTextColor: ink,
            tertiaryColor: color('--amber-tint', '#faf2ec'),
            tertiaryBorderColor: color('--amber', '#80502e'),
            tertiaryTextColor: ink,
            lineColor: color('--muted', '#606b7b'),
            textColor: ink,
            mainBkg: color('--blue-tint', '#eef2ff'),
            nodeBorder: color('--blue', '#264beb'),
            clusterBkg: color('--paper', '#fbfcfe'),
            clusterBorder: line,
            edgeLabelBackground: surface,
            noteBkgColor: color('--amber-tint', '#faf2ec'),
            noteBorderColor: color('--amber', '#80502e'),
            noteTextColor: ink,
            pie1: series[0],
            pie2: series[1],
            pie3: series[2],
            pie4: series[3],
            pie5: series[4],
            pieStrokeColor: surface,
            pieOuterStrokeColor: line,
            pieSectionTextColor: surface,
            pieTitleTextColor: ink,
            pieLegendTextColor: ink,
            xyChart: {plotColorPalette: series.join(', ')}
        };
    }

    // Builds the diagram from Mermaid's SVG markup without letting the page apply its inline styles:
    // <style> text becomes a constructed stylesheet and style attributes are set through element.style.
    // The markup is parsed by DOMParser, whose documents do not enforce the page's policy; parsing it into
    // a <template> or innerHTML would log a CSP violation for every style attribute.
    function mount(diagram, markup) {
        const parsed = new DOMParser().parseFromString(markup, 'text/html');
        const svg = parsed.body.querySelector('svg');
        if (!svg) throw new Error('Mermaid returned no SVG');
        const sheets = Array.from(svg.querySelectorAll('style')).map(style => {
            const sheet = new CSSStyleSheet();
            sheet.replaceSync(style.textContent);
            style.remove();
            return sheet;
        });
        const inline = [svg, ...svg.querySelectorAll('[style]')]
            .filter(element => element.hasAttribute('style'))
            .map(element => {
                const css = element.getAttribute('style');
                element.removeAttribute('style');
                return [element, css];
            });
        const adopted = document.adoptNode(svg);
        inline.forEach(([element, css]) => {
            element.style.cssText = css;
        });

        if (!diagram.figure) {
            diagram.figure = document.createElement('figure');
            diagram.figure.className = 'diagram';
            diagram.pre.replaceWith(diagram.figure);
        }
        diagram.figure.replaceChildren(adopted);
        document.adoptedStyleSheets = document.adoptedStyleSheets
            .filter(sheet => !diagram.sheets.includes(sheet))
            .concat(sheets);
        diagram.sheets = sheets;
    }

    async function renderAll() {
        const mermaid = window.mermaid;
        if (!mermaid) return;
        const theme = root.dataset.theme || 'light';
        if (theme === renderedTheme) return;
        renderedTheme = theme;
        mermaid.initialize({
            startOnLoad: false,
            securityLevel: 'strict',
            theme: 'base',
            themeVariables: themeVariables()
        });
        for (const diagram of diagrams) {
            try {
                const {svg} = await mermaid.render(`mermaid-diagram-${++sequence}`, diagram.source);
                mount(diagram, svg);
            } catch (_) {
                // Keep the source (or the previous rendering) if this diagram cannot be drawn.
            }
        }
    }

    // Renders run one after another, so a theme switch mid-render cannot interleave with it.
    function scheduleRender() {
        rendering = rendering.then(renderAll, renderAll);
    }

    // Load the diagram library only on articles that contain a Mermaid block.
    const script = document.createElement('script');
    script.src = '/vendor/mermaid/mermaid.min.js';
    script.async = true;
    script.addEventListener('load', () => {
        scheduleRender();
        // Redraw in the new palette when the reader switches between light and dark mode.
        if (typeof MutationObserver === 'function') {
            new MutationObserver(scheduleRender).observe(root, {attributes: true, attributeFilter: ['data-theme']});
        }
    });
    document.head.appendChild(script);
})();
