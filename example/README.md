# Interactive storage claims

This browser application runs the ten `testing` claims from `test/datascript/storage/sql/test_core.cljs` and `test/datascript/storage/sql/test_sqlite_wasm.cljs` against the real ClojureScript storage implementation and SQLite WASM.

Each claim uses a fresh `:memory:` database. The page shows:

- the evaluated ClojureScript form with syntax coloring;
- the value returned to the REPL-style runner, also syntax-colored;
- every intercepted `make`, `execute!`, `store-impl`, `restore-impl`, `list-impl`, and `delete-impl` call, including its answer and syntax-colored trace;
- an independent pass/fail verification.

Calls are also logged to the browser console with a `[storage]` prefix. SQLite connection return values are summarized as `{:sqlite-db ":memory:"}` in the trace; top-level answers are printed in full.

## Run locally

```bash
npm ci
npm run start:example
```

The script prints a loopback-only URL. Open the `/example/` path it prints. To run the claims automatically, append `?autorun=1` to that URL.

## Verify and generate the report

```bash
npx puppeteer browsers install chrome
npm run test:example
```

The verification script clicks every individual claim button, clicks **Run all claims**, prints the `[storage]` call log, checks all ten results in headless Chromium, and regenerates:

- `docs/test-report.json`;
- `docs/test-report.md`;
- `docs/index.html`.

The generated documentation links back to this application. The GitHub Pages workflow builds and verifies the same app before publishing the documentation at the repository's GitHub Pages URL.
