# Unreleased

- ClojureScript support via `@sqlite.org/sqlite-wasm` (browser + Node.js)
- CLJS test suite with `shadow-cljs :node-test`
- CI pipeline: JVM tests, CLJS tests, and browser demo E2E
- `make` now exposes `:opts` in the returned storage map
- Updated README with CLJS usage guide

# 2.1.0

- Type hints
- `:max-conn` and `:max-idle-conn` options for pool

# 2.0.0

- [ BREAKING ] `datascript.storage.sql.core/make` now accepts `javax.sql.DataSource` instead of `java.sql.Connection`
- Added simple connection pool `datascript.storage.sql.core/pool`

# 1.0.0

- Support `:h2`, `:mysql`, `:postgresql` dbtypes

# 0.1.0

- Initial `:sqlite` support
