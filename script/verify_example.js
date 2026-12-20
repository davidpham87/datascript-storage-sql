const fs = require('fs');
const path = require('path');
const puppeteer = require('puppeteer');
const { highlightClojure } = require('../example/highlight.js');
const { createExampleServer } = require('./example_server');
const { renderHtml, renderMarkdown } = require('./render_report');

const root = path.resolve(__dirname, '..');

function listen(server) {
  return new Promise((resolve, reject) => {
    server.once('error', reject);
    server.listen(0, '127.0.0.1', () => resolve(server.address().port));
  });
}

function close(server) {
  return new Promise(resolve => server.close(resolve));
}

async function verify() {
  const safetyCheck = highlightClojure('(identity "<script>")');
  if (safetyCheck.includes('<script>') || !safetyCheck.includes('tok-string')) {
    throw new Error('Syntax highlighter escaping check failed');
  }

  const server = createExampleServer();
  let browser;
  const pageErrors = [];

  try {
    const port = await listen(server);
    browser = await puppeteer.launch({
      headless: true,
      args: ['--no-sandbox', '--disable-setuid-sandbox']
    });
    const page = await browser.newPage();
    page.on('pageerror', error => pageErrors.push(error.message));
    page.on('console', message => {
      const text = message.text();
      if (text.startsWith('[storage]')) console.log(text);
    });
    page.on('response', response => {
      if (response.status() >= 400) {
        pageErrors.push(`HTTP ${response.status()}: ${response.url()}`);
      }
    });

    await page.goto(`http://127.0.0.1:${port}/example/`, { waitUntil: 'domcontentloaded' });
    await page.waitForFunction(() => {
      const api = window.datascriptStorageSqlExample;
      const summary = document.getElementById('summary');
      return api && (summary.dataset.status === 'ready' || summary.dataset.status === 'failed');
    }, { timeout: 30000 });

    const initialStatus = await page.$eval('#summary', element => element.dataset.status);
    if (initialStatus === 'failed') {
      throw new Error(await page.$eval('#error', element => element.textContent));
    }

    const ids = await page.evaluate(() => window.datascriptStorageSqlExample.getClaimIds());
    if (ids.length !== 10) {
      throw new Error(`Expected 10 claims, found ${ids.length}`);
    }

    for (const id of ids) {
      await page.click(`[data-run-claim="${id}"]`);
      await page.waitForFunction(claimId => {
        const card = document.querySelector(`[data-claim-id="${claimId}"]`);
        return card && ['passed', 'failed'].includes(card.dataset.status);
      }, { timeout: 10000 }, id);
    }

    await page.click('#run-all');
    await page.waitForFunction(() => {
      return ['passed', 'failed'].includes(document.getElementById('summary').dataset.status);
    }, { timeout: 30000 });

    const tokenCount = await page.$$eval('#claims pre code span[class^="tok-"]', nodes => nodes.length);
    if (tokenCount === 0) {
      throw new Error('No syntax token spans found in interactive HTML');
    }

    const report = await page.evaluate(() => window.datascriptStorageSqlExample.getReport());
    const html = renderHtml(report);
    if (!html.includes('class="tok-')) {
      throw new Error('No syntax token spans found in generated HTML');
    }

    const docs = path.join(root, 'docs');
    fs.mkdirSync(docs, { recursive: true });
    fs.writeFileSync(path.join(docs, 'test-report.json'), `${JSON.stringify(report, null, 2)}\n`);
    fs.writeFileSync(path.join(docs, 'test-report.md'), renderMarkdown(report));
    fs.writeFileSync(path.join(docs, 'index.html'), html);
    console.log(`Syntax highlighting: ${tokenCount} token spans in interactive HTML.`);

    for (const claim of report.claims) {
      console.log(`${claim.status.toUpperCase()} ${claim.id}: ${claim.trace.length} traced calls`);
      if (!claim.code || !claim.answer || !claim.trace.length) {
        throw new Error(`Incomplete evidence for ${claim.id}`);
      }
    }

    const failures = report.claims.filter(claim => claim.status !== 'passed');
    if (failures.length) {
      throw new Error(`Failed claims: ${failures.map(claim => claim.id).join(', ')}`);
    }
    if (pageErrors.length) {
      throw new Error(pageErrors.join('\n'));
    }

    console.log(`Verified ${report.claims.length}/${report.claims.length} claims with SQLite ${report.sqliteVersion}.`);
    console.log('Wrote docs/index.html, docs/test-report.md, and docs/test-report.json.');
  } finally {
    if (browser) await browser.close();
    if (server.listening) await close(server);
  }
}

verify().catch(error => {
  console.error(error);
  process.exitCode = 1;
});
