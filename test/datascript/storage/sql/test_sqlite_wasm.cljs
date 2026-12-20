(ns datascript.storage.sql.test-sqlite-wasm
  (:require
    [cljs.test :refer [deftest is testing async]]
    [cljs.core.async :refer [go <!]]
    [cljs.core.async.interop :refer-macros [<p!]]
    ["@sqlite.org/sqlite-wasm" :default sqlite3InitModule]
    [datascript.storage.sql.core :as storage-sql]
    [datascript.storage.sql.test-core :as test-core]))

(defonce ^:private sqlite3-promise
  (delay
    (sqlite3InitModule #js {:print (fn [] nil) :printErr (fn [] nil)})))

(defn- make-db [sqlite3]
  (let [oo1 (aget sqlite3 "oo1")
        DB  (aget oo1 "DB")]
    (new DB ":memory:" "ct")))

(defn- run-test [done f]
  (go
    (let [sqlite3 (<p! @sqlite3-promise)
          db      (make-db sqlite3)]
      (try
        (f db)
        (catch :default e
          (is false (str "Test failed: " e "\n" (.-stack e))))
        (finally
          (.close db)
          (done))))))

(deftest test-sqlite-wasm-storage
  (async done
    (run-test done
      (fn [db]
        (let [storage (storage-sql/make db {:dbtype :sqlite})]
          (test-core/test-storage-impl storage))))))

(deftest test-sqlite-wasm-binary
  (async done
    (run-test done
      (fn [db]
        (test-core/test-storage-binary
          (fn [opts]
            (storage-sql/make db (merge {:dbtype :sqlite} opts))))))))

(deftest test-sqlite-wasm-batch-operations
  (async done
    (run-test done
      (fn [db]
        (let [storage (storage-sql/make db {:dbtype :sqlite :batch-size 2})]
          (testing "Batch store with batch-size 2"
            (let [segments (mapv (fn [i]
                                   [(+ 5000 i) {:level 0 :keys [[i :name (str "Person-" i) i]]}])
                                 (range 10))]
              (test-core/call-store storage segments)
              (doseq [[addr data] segments]
                (is (= data (test-core/call-restore storage addr))))))
          (testing "Batch delete"
            (let [addrs (test-core/call-list storage)
                  n     (count addrs)]
              (is (>= n 10))
              (test-core/call-delete storage (take 5 addrs))
              (is (= (- n 5) (count (test-core/call-list storage)))))))))))

(deftest test-sqlite-wasm-custom-table
  (async done
    (run-test done
      (fn [db]
        (let [storage (storage-sql/make db {:dbtype :sqlite :table "my_segments"})]
          (testing "Custom table name"
            (let [addr 6000
                  data {:level 0 :keys [[1 :name "Custom" 1]]}]
              (test-core/call-store storage [[addr data]])
              (is (= data (test-core/call-restore storage addr)))
              (is (contains? (set (test-core/call-list storage)) addr)))))))))
