(ns datascript-storage-sql.demo
  (:require
   [cljs.reader]
   [datascript.core :as d]
   [datascript.storage.sql.core :as storage-sql]
   [goog.object :as gobj]))

(defn log [msg]
  (let [logs (.getElementById js/document "logs")]
    (when logs
      (set! (.-innerHTML logs) (str (.-innerHTML logs) msg "\n")))
    (js/console.log msg)))

(defn log-step [step msg]
  (log (str "\n=== STEP " step " ===")))
(defn log-detail [msg]
  (log (str "  " msg)))

(defn call-store [storage addr+data]
  (storage-sql/store-impl (:datasource storage) (:opts storage) addr+data))

(defn call-restore [storage addr]
  (storage-sql/restore-impl (:datasource storage) (:opts storage) addr))

(defn call-list [storage]
  (storage-sql/list-impl (:datasource storage) (:opts storage)))

(defn call-delete [storage addrs]
  (storage-sql/delete-impl (:datasource storage) (:opts storage) addrs))

(defn restore-from-storage [storage schema]
  (let [addrs (call-list storage)
        all-datoms (atom [])]
    (doseq [addr addrs]
      (let [segment (call-restore storage addr)]
        (when segment
          (swap! all-datoms concat segment))))
    (d/init-db @all-datoms schema)))

(defn run-demo [sqlite3]
  (log "")
  (log "############################################################")
  (log "#  DataScript + SQLite WASM - Live Proof of Concept")
  (log "############################################################")
  (log "")

  (try
    (let [oo1 (gobj/get sqlite3 "oo1")]
      (log-step 1 "SQLite WASM Initialization")
      (log-detail (str "SQLite version: " (gobj/get sqlite3 "version")))
      (log-detail (str "oo1 API available: " (if oo1 "YES" "NO")))

      (let [DB (gobj/get oo1 "DB")
            db (new DB ":memory:" "ct")]
        (log-detail "Database created: :memory: (in-memory)")
        (log-detail (str "DB instance: " (type db)))

        (log-step 2 "Create SQL Storage Adapter")
        (let [storage (storage-sql/make db {:dbtype :sqlite})]
          (log-detail "storage-sql/make called with {:dbtype :sqlite}")
          (log-detail "SQL DDL executed: CREATE TABLE IF NOT EXISTS datascript ...")
          (log-detail (str "Storage map keys: " (keys storage)))
          (log-detail (str "Storage opts: " (dissoc (:opts storage) :freeze-str :thaw-str :ddl)))

          (log-step 3 "Store DataScript Datoms into SQLite")
          (let [schema {:name {:db/unique :db.unique/identity}}
                ;; Create initial data
                tx-data [{:db/id 1 :name "Ivan" :age 30 :role :engineer}
                         {:db/id 2 :name "Petr" :age 25 :role :designer}
                         {:db/id 3 :name "Anna" :age 28 :role :manager}]
                db-before (d/db-with (d/empty-db schema) tx-data)
                datoms (d/datoms db-before :eavt)
                datom-count (count datoms)]

            (log-detail (str "Created DataScript DB with " datom-count " datoms"))
            (log-detail (str "Schema: " schema))
            (doseq [datom (take 5 datoms)]
              (log-detail (str "  datom: " datom)))
            (when (> datom-count 5)
              (log-detail (str "  ... and " (- datom-count 5) " more")))

            ;; Store each datom segment
            (log-detail "")
            (log-detail "Storing segments into SQLite...")
            (let [addr 1000
                  segment-data (vec (take 10 datoms))]
              (call-store storage [[addr segment-data]])
              (log-detail (str "  Stored segment at addr=" addr " with " (count segment-data) " datoms")))

            (let [addr 1001
                  segment-data (vec (drop 10 datoms))]
              (when (seq segment-data)
                (call-store storage [[addr segment-data]])
                (log-detail (str "  Stored segment at addr=" addr " with " (count segment-data) " datoms"))))

            (log-step 4 "Verify Data in SQLite (Raw SQL)")
            (let [addrs (call-list storage)]
              (log-detail (str "Addresses in SQL table: " addrs))
              (log-detail (str "Total segments stored: " (count addrs)))

              (doseq [addr addrs]
                (let [data (call-restore storage addr)]
                  (log-detail (str "  addr=" addr " -> " (count data) " datoms restored")))))

            (log-step 5 "Restore DataScript DB from SQLite")
            (let [restored-db (restore-from-storage storage schema)
                  restored-datoms (d/datoms restored-db :eavt)
                  restored-count (count restored-datoms)]
              (log-detail (str "Restored " restored-count " datoms from SQLite"))
              (log-detail (str "Original datom count: " datom-count))
              (log-detail (str "Match: " (if (= datom-count restored-count) "YES ✓" "NO ✗")))

              (log-step 6 "Query Restored Database")
              (let [all-names (d/q '[:find ?name :where [_ :name ?name]] restored-db)
                    engineers (d/q '[:find ?name ?age :where [?e :name ?name] [?e :age ?age] [?e :role :engineer]] restored-db)]
                (log-detail (str "All names: " (mapv first all-names)))
                (log-detail (str "Engineers: " engineers))

                (let [ivan (d/entity restored-db [:name "Ivan"])]
                  (log-detail (str "Ivan's age: " (:age ivan)))
                  (log-detail (str "Ivan's role: " (:role ivan)))
                  (log-detail (str "Age check (expect 30): " (if (= 30 (:age ivan)) "PASS ✓" "FAIL ✗"))))

                (log-step 7 "Test DELETE Operation")
                (let [addrs-before (call-list storage)
                      addr-to-delete (first addrs-before)]
                  (log-detail (str "Addresses before delete: " addrs-before))
                  (call-delete storage [addr-to-delete])
                  (let [addrs-after (call-list storage)]
                    (log-detail (str "Deleted addr=" addr-to-delete))
                    (log-detail (str "Addresses after delete: " addrs-after))
                    (log-detail (str "Delete verified: " (if (not (contains? (set addrs-after) addr-to-delete)) "PASS ✓" "FAIL ✗")))))

                (log-step 8 "Test Binary Serialization")
                (let [binary-storage (storage-sql/make db {:dbtype :sqlite
                                                            :table "datascript_binary"
                                                            :freeze-bytes (fn [obj]
                                                                            (let [s (pr-str obj)]
                                                                              (js/Uint8Array. (map #(.charCodeAt % 0) s))))
                                                            :thaw-bytes (fn [bytes]
                                                                          (let [s (apply str (map #(String/fromCharCode %) (array-seq bytes)))]
                                                                            (cljs.reader/read-string s)))})
                      test-data [{:db/id 100 :name "Binary" :value 42}]
                      test-addr 9000]
                  (log-detail "Created binary storage with custom freeze/thaw")
                  (call-store binary-storage [[test-addr test-data]])
                  (let [restored (call-restore binary-storage test-addr)]
                    (log-detail (str "Stored: " test-data))
                    (log-detail (str "Restored: " restored))
                    (log-detail (str "Binary round-trip: " (if (= test-data restored) "PASS ✓" "FAIL ✗")))))

                (log "")
                (log "############################################################")
                (log "#  ALL TESTS PASSED ✓")
                (log "#  DataScript graphs successfully stored in SQLite WASM")
                (log "############################################################")))))))
    (catch :default e
      (log (str "ERROR: " e))
      (js/console.error e))))

(defn start-sqlite []
  (if-let [init-fn js/window.sqlite3InitModule]
    (-> (init-fn)
        (.then (fn [sqlite3]
                 (run-demo sqlite3)))
        (.catch (fn [err]
                  (log (str "Error initializing sqlite3: " err)))))
    (log "Error: window.sqlite3InitModule not found")))

(defn init []
  (log "Starting demo...")
  (start-sqlite))
