// Builds Guida-Sonora.pdf from the chapters: node guida/build-pdf.js (needs pandoc and Playwright with Chromium).
const fs = require('fs');
const path = require('path');
const { execFileSync } = require('child_process');
const { chromium } = require('playwright');

const here = __dirname;
const chapters = fs.readdirSync(here).filter((f) => /^\d\d-.*\.md$/.test(f)).sort();

const markdown = chapters.map((file) => {
    const anchor = file.replace(/\.md$/, '');
    return fs.readFileSync(path.join(here, file), 'utf8')
        // Cross-chapter links become in-document anchors.
        .replace(/\]\(\d\d-[a-z-]+\.md#([a-z0-9-]+)\)/g, '](#$1)')
        .replace(/\]\((\d\d-[a-z-]+)\.md\)/g, '](#$1)')
        .replace(/^# (.+)$/m, `# $1 {#${anchor}}`);
}).join('\n\n');

const html = execFileSync('pandoc', [
    '-f', 'gfm+attributes', '-t', 'html', '-s', '--toc', '--toc-depth=1',
    '--metadata', 'title=Guida di Sonora', '--metadata', 'lang=it',
    '--template', path.join(here, 'pdf-template.html'),
], { input: markdown, encoding: 'utf8' });

const htmlFile = path.join(here, '.guida.html');
fs.writeFileSync(htmlFile, html);
(async () => {
    const browser = await chromium.launch();
    try {
        const page = await browser.newPage();
        await page.goto('file://' + htmlFile);
        await page.pdf({
            path: path.join(here, 'Guida-Sonora.pdf'),
            format: 'A4',
            margin: { top: '18mm', bottom: '18mm', left: '18mm', right: '18mm' },
            printBackground: true,
            displayHeaderFooter: true,
            headerTemplate: '<span></span>',
            footerTemplate: '<div style="font-size:8px;width:100%;text-align:center;color:#777">' +
                'Guida di Sonora · <span class="pageNumber"></span></div>',
        });
    } finally {
        await browser.close();
        if (!process.env.KEEP_HTML) fs.unlinkSync(htmlFile);
    }
})();
