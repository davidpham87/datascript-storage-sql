const http = require('http');
const path = require('path');
const serveHandler = require('serve-handler');

function createExampleServer() {
  return http.createServer((request, response) => {
    return serveHandler(request, response, {
      public: path.resolve(__dirname, '..'),
      headers: [
        {
          source: '**/*',
          headers: [
            { key: 'Cross-Origin-Embedder-Policy', value: 'require-corp' },
            { key: 'Cross-Origin-Opener-Policy', value: 'same-origin' }
          ]
        }
      ]
    });
  });
}

if (require.main === module) {
  const server = createExampleServer();
  server.listen(0, '127.0.0.1', () => {
    const address = server.address();
    console.log(`Interactive example: http://127.0.0.1:${address.port}/example/`);
    console.log('Press Ctrl+C to stop.');
  });
}

module.exports = { createExampleServer };
