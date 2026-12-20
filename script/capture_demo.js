const puppeteer = require('puppeteer');
const http = require('http');
const serveHandler = require('serve-handler');
const fs = require('fs');

const server = http.createServer((request, response) => {
  return serveHandler(request, response, {
    public: 'public',
    headers: [
      {
        source: '**/*.wasm',
        headers: [
          { key: 'Cross-Origin-Embedder-Policy', value: 'require-corp' },
          { key: 'Cross-Origin-Opener-Policy', value: 'same-origin' }
        ]
      },
      {
        source: '**/*.js',
        headers: [
          { key: 'Cross-Origin-Embedder-Policy', value: 'require-corp' },
          { key: 'Cross-Origin-Opener-Policy', value: 'same-origin' }
        ]
      },
      {
        source: '**/*.mjs',
        headers: [
          { key: 'Cross-Origin-Embedder-Policy', value: 'require-corp' },
          { key: 'Cross-Origin-Opener-Policy', value: 'same-origin' }
        ]
      },
      {
        source: '**/*.html',
        headers: [
          { key: 'Cross-Origin-Embedder-Policy', value: 'require-corp' },
          { key: 'Cross-Origin-Opener-Policy', value: 'same-origin' }
        ]
      }
    ]
  });
});

const PORT = 8080;

server.listen(PORT, async () => {
  console.log(`Server running at http://localhost:${PORT}`);

  let browser;
  const logs = [];

  try {
    browser = await puppeteer.launch({
      headless: true,
      args: ['--no-sandbox', '--disable-setuid-sandbox']
    });
    const page = await browser.newPage();

    // Capture console logs
    page.on('console', msg => {
      const text = msg.text();
      logs.push(text);
      console.log('PAGE LOG:', text);
    });

    page.on('response', response => {
      if (response.status() === 404) {
        console.log('404 Not Found:', response.url());
      }
    });

    page.on('requestfailed', request => {
      console.log('Request failed:', request.url(), request.failure().errorText);
    });

    // Go to the page
    await page.goto(`http://localhost:${PORT}`, { waitUntil: 'domcontentloaded' });

    // Wait for the success message
    try {
      await page.waitForFunction(
        () => document.getElementById('logs') && 
              document.getElementById('logs').innerText.includes('ALL TESTS PASSED'),
        { timeout: 30000 }
      );
      console.log('\n=== DEMO COMPLETED SUCCESSFULLY ===\n');
    } catch (e) {
      console.error('Demo did not complete within timeout.');
      // Get current logs anyway
      const currentLogs = await page.$eval('#logs', el => el.innerText).catch(() => 'Could not get logs');
      console.log('Current logs:', currentLogs);
    }

    // Get the full log text
    const logText = await page.$eval('#logs', el => el.innerText).catch(() => '');
    fs.writeFileSync('/tmp/demo-output.txt', logText);
    fs.writeFileSync('/tmp/demo-console.txt', logs.join('\n'));

    // Take a screenshot
    await page.screenshot({ path: '/tmp/demo-screenshot.png', fullPage: true });
    console.log('Screenshot saved to /tmp/demo-screenshot.png');
    console.log('Logs saved to /tmp/demo-output.txt');

  } catch (error) {
    console.error('An error occurred:', error);
    process.exit(1);
  } finally {
    if (browser) await browser.close();
    server.close();
  }
});
