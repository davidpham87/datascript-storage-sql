# SQL Storage implementation for DataScript

See [datascript/doc/storage.md](https://github.com/tonsky/datascript/blob/master/docs/storage.md)

Supports both **JVM (Clojure/JDBC)** and **Browser/Node.js (ClojureScript/SQLite WASM)**.

## JVM Usage

Add this to `deps.edn`:

```clj
io.github.tonsky/datascript-storage-sql {:mvn/version "2.1.0"}
```

Create storage by passing in `javax.sql.DataSource` and `:dbtype` option:

```clj
(def datasource
  (doto (org.sqlite.SQLiteDataSource.)
    (.setUrl "jdbc:sqlite:target/db.sqlite")))

(def storage
  (storage-sql/make datasource
    {:dbtype :sqlite}))
```

You can also pass optional options:

```clj
(storage-sql/make datasource
  {:dbtype     :sqlite
   :batch-size 1000
   :table      "datascript"
   :ddl        "create table if not exists datascript (addr INTEGER primary key, content TEXT)"
   :freeze-str pr-str
   :thaw-str   clojure.edn/read-string})
```

Or use binary serialization:

```clj
(storage-sql/make datasource
  {:dbtype :sqlite
   :freeze-bytes
   (fn ^bytes [obj]
     (with-open [out (ByteArrayOutputStream.)]
       (t/write (t/writer out :msgpack) obj)
       (.toByteArray out)))
   :thaw-bytes
   (fn [^bytes b]
     (t/read
      (t/reader (ByteArrayInputStream. b) :msgpack)))})
```

After that, use it as any other storage:

```clj
(d/create-conn schema {:storage storage})
;; or
(d/store db storage)
```

Currently supported `:dbtype`-s:

- `:h2`
- `:mysql`
- `:postgresql`
- `:sqlite`

If your JDBC driver only provides you with `DataSource` and you want to add some basic pooling on top, use `storage-sql/pool`:

```clj
(def datasource
  (doto (SQLiteDataSource.)
    (.setUrl "jdbc:sqlite:target/db.sqlite")))

(def pooled-datasource
  (storage-sql/pool datasource
    {:max-conn      10
     :max-idle-conn 4}))

(def storage
  (storage-sql/make pooled-datasource
    {:dbtype :sqlite}))
```

`pool` takes non-pooled `DataSource` and returns new `DataSource` that pools connections for you.

If you used pool to create storage, you can close it this way:

```clj
(storage-sql/close storage)
```

## ClojureScript Usage (SQLite WASM)

See the detailed [SQLite WASM Guide](public/docs/sql-wasm-guide.md).

### Quick Start

1. Install the WASM package:

```bash
npm install @sqlite.org/sqlite-wasm
```

2. Copy WASM assets to your public directory:

```bash
mkdir -p public/wasm && cp -r node_modules/@sqlite.org/sqlite-wasm/sqlite-wasm/jswasm/* public/wasm/
```

3. Load the script in your HTML:

```html
<script src="wasm/sqlite3.js"></script>
```

4. Create storage in ClojureScript:

```clj
(ns my-app.core
  (:require
    [datascript.core :as d]
    [datascript.storage.sql.core :as storage-sql]
    [cljs.core.async :refer [go]]
    [cljs.core.async.interop :refer-macros [<p!]]))

(defn init-db []
  (go
    (let [sqlite3 (<p! (js/sqlite3InitModule))
          oo1     (.-oo1 sqlite3)
          db      (new (.-DB oo1) ":memory:" "ct")
          storage (storage-sql/make db {:dbtype :sqlite})]
      (d/create-conn {} {:storage storage}))))
```

### Important Notes for CLJS

- **Connection lifecycle**: You manage the DB connection. The library uses the connection you pass to `make` directly.
- **Persistence**: Use `":memory:"` for transient storage, or a filename for OPFS-based persistence (requires COOP/COEP headers).
- **No pooling**: Connection pooling is JVM-only. CLJS uses a single connection.

See [API Inconsistencies](public/docs/api-inconsistencies.md) for a detailed comparison of CLJ vs CLJS behavior.

## Testing

```bash
# JVM tests (H2, SQLite, Pool)
./script/test_all.sh

# CLJS tests (SQLite WASM on Node.js)
npm install
npm run test:cljs

# Browser demo E2E test
npm run test:demo

# Interactive claims, E2E verification, and report generation
npx puppeteer browsers install chrome
npm run test:example

# Serve the interactive example on loopback
npm run start:example
```

The interactive example covers each CLJS test claim and displays the evaluated code, REPL answer, and function-call trace. See [the example guide](example/README.md) and [the generated test report](docs/test-report.md). The GitHub Pages workflow publishes the report and app at `https://davidpham87.github.io/datascript-storage-sql/` after the documentation workflow runs on `main`.

## License

Copyright © 2023 Nikita Prokopov

Licensed under [MIT License](LICENSE).
