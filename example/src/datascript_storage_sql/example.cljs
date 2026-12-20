(ns datascript-storage-sql.example
  (:require
    [cljs.reader]
    [datascript.storage.sql.core :as storage-sql]
    [datascript.storage.sql.test-core :as test-core]
    [goog.object :as gobj]))

(def single-data
  {:level 0 :keys [[1 :name "Ivan" 1]]})

(def multiple-segments
  [[2000 {:level 0 :keys [[1 :name "Ivan" 1]]}]
   [2001 {:level 0 :keys [[2 :name "Petr" 2]]}]
   [2002 {:level 1 :keys [[1 :name "Ivan" 1]] :addresses [2000 2001]}]])

(def overwrite-v1
  {:level 0 :keys [[1 :name "Ivan" 1]]})

(def overwrite-v2
  {:level 0 :keys [[1 :name "Updated" 1]]})

(def binary-data
  {:level 0 :keys [[1 :name "Binary" 1]]})

(def custom-data
  {:level 0 :keys [[1 :name "Custom" 1]]})

(def batch-segments
  (mapv (fn [i]
          [(+ 5000 i) {:level 0 :keys [[i :name (str "Person-" i) i]]}])
        (range 10)))

(defn freeze-bytes [obj]
  (let [s (pr-str obj)]
    (js/Uint8Array. (map #(.charCodeAt % 0) s))))

(defn thaw-bytes [bytes]
  (let [s (apply str (map #(String/fromCharCode %) (array-seq bytes)))]
    (cljs.reader/read-string s)))

(def claims
  [{:id "single-segment"
    :title "Store and restore a single segment"
    :code "(let [data {:level 0 :keys [[1 :name \"Ivan\" 1]]}]\n  (call-store storage [[1000 data]])\n  (call-restore storage 1000))"
    :run (fn [storage]
           (test-core/call-store storage [[1000 single-data]])
           (test-core/call-restore storage 1000))
    :verify (fn [answer] (= single-data answer))}
   {:id "multiple-segments"
    :title "Store and restore multiple segments"
    :code (str "(let [segments " (pr-str multiple-segments) "]\n  (call-store storage segments)\n  (mapv (fn [[addr _]] (call-restore storage addr)) segments))")
    :run (fn [storage]
           (test-core/call-store storage multiple-segments)
           (mapv (fn [[addr _]] (test-core/call-restore storage addr)) multiple-segments))
    :verify (fn [answer] (= (mapv second multiple-segments) answer))}
   {:id "list-addresses"
    :title "List addresses returns all stored addresses"
    :code (str "(doseq [segment " (pr-str multiple-segments) "]\n  (call-store storage [segment]))\n(sort (call-list storage))")
    :run (fn [storage]
           (doseq [segment multiple-segments]
             (test-core/call-store storage [segment]))
           (sort (test-core/call-list storage)))
    :verify (fn [answer]
              (and (every? integer? answer)
                   (every? (set answer) (map first multiple-segments))))}
   {:id "missing-address"
    :title "Restore non-existent address returns nil"
    :code "(call-restore storage 999999)"
    :run (fn [storage] (test-core/call-restore storage 999999))
    :verify nil?}
   {:id "delete-segments"
    :title "Delete removes segments"
    :code (str "(call-store storage " (pr-str multiple-segments) ")\n(let [before (call-list storage)\n      deleted (vec (take 2 before))]\n  (call-delete storage deleted)\n  {:before before\n   :deleted deleted\n   :after (call-list storage)})")
    :run (fn [storage]
           (test-core/call-store storage multiple-segments)
           (let [before (test-core/call-list storage)
                 deleted (vec (take 2 before))]
             (test-core/call-delete storage deleted)
             {:before before
              :deleted deleted
              :after (test-core/call-list storage)}))
    :verify (fn [{:keys [before deleted after]}]
              (and (= (- (count before) 2) (count after))
                   (every? #(not (contains? (set deleted) %)) after)))}
   {:id "overwrite-address"
    :title "Overwrite existing address"
    :code "(let [v1 {:level 0 :keys [[1 :name \"Ivan\" 1]]}\n      v2 {:level 0 :keys [[1 :name \"Updated\" 1]]}]\n  (call-store storage [[3000 v1]])\n  (let [first-value (call-restore storage 3000)]\n    (call-store storage [[3000 v2]])\n    {:first first-value\n     :second (call-restore storage 3000)}))"
    :run (fn [storage]
           (test-core/call-store storage [[3000 overwrite-v1]])
           (let [first-value (test-core/call-restore storage 3000)]
             (test-core/call-store storage [[3000 overwrite-v2]])
             {:first first-value
              :second (test-core/call-restore storage 3000)}))
    :verify (fn [answer]
              (and (= overwrite-v1 (:first answer))
                   (= overwrite-v2 (:second answer))))}
   {:id "binary-round-trip"
    :title "Binary serialization round-trip"
    :opts {:freeze-bytes freeze-bytes :thaw-bytes thaw-bytes}
    :code "(let [data {:level 0 :keys [[1 :name \"Binary\" 1]]}]\n  (call-store storage [[4000 data]])\n  (call-restore storage 4000))"
    :run (fn [storage]
           (test-core/call-store storage [[4000 binary-data]])
           (test-core/call-restore storage 4000))
    :verify (fn [answer] (= binary-data answer))}
   {:id "batch-store"
    :title "Batch store with batch-size 2"
    :opts {:batch-size 2}
    :code (str "(let [segments " (pr-str batch-segments) "]\n  (call-store storage segments)\n  (let [restored (mapv (fn [[addr _]] (call-restore storage addr)) segments)]\n    {:stored (count segments)\n     :restored (count restored)\n     :round-trip? (= (mapv second segments) restored)}))")
    :run (fn [storage]
           (test-core/call-store storage batch-segments)
           (let [restored (mapv (fn [[addr _]] (test-core/call-restore storage addr)) batch-segments)]
             {:stored (count batch-segments)
              :restored (count restored)
              :round-trip? (= (mapv second batch-segments) restored)}))
    :verify (fn [answer]
              (and (= 10 (:stored answer))
                   (= 10 (:restored answer))
                   (:round-trip? answer)))}
   {:id "batch-delete"
    :title "Batch delete with batch-size 2"
    :opts {:batch-size 2}
    :code (str "(let [segments " (pr-str batch-segments) "]\n  (call-store storage segments)\n  (let [before (call-list storage)\n        deleted (vec (take 5 before))]\n    (call-delete storage deleted)\n    (let [after (call-list storage)]\n      {:before (count before)\n       :after (count after)\n       :removed? (every? #(not (contains? (set deleted) %)) after)})))")
    :run (fn [storage]
           (test-core/call-store storage batch-segments)
           (let [before (test-core/call-list storage)
                 deleted (vec (take 5 before))]
             (test-core/call-delete storage deleted)
             (let [after (test-core/call-list storage)]
               {:before (count before)
                :after (count after)
                :removed? (every? #(not (contains? (set deleted) %)) after)})))
    :verify (fn [answer]
              (and (= 10 (:before answer))
                   (= 5 (:after answer))
                   (:removed? answer)))}
   {:id "custom-table"
    :title "Custom table name"
    :opts {:table "my_segments"}
    :code "(let [data {:level 0 :keys [[1 :name \"Custom\" 1]]}]\n  (call-store storage [[6000 data]])\n  {:restored (call-restore storage 6000)\n   :listed? (contains? (set (call-list storage)) 6000)})"
    :run (fn [storage]
           (test-core/call-store storage [[6000 custom-data]])
           {:restored (test-core/call-restore storage 6000)
            :listed? (contains? (set (test-core/call-list storage)) 6000)})
    :verify (fn [answer]
              (and (= custom-data (:restored answer))
                   (:listed? answer)))}])

(defn printable [value]
  (binding [*print-length* 40
            *print-level* 6]
    (pr-str value)))

(defn printable-opts [opts]
  (cond-> (select-keys opts [:dbtype :table :batch-size])
    (or (:freeze-bytes opts) (:thaw-bytes opts)) (assoc :binary? true)))

(defn tracer [trace format-call f format-answer]
  (let [invoke (fn [args]
                 (let [call (format-call args)
                       index (count @trace)]
                   (swap! trace conj {:call call :answer "…"})
                   (js/console.log (str "[storage] CALL " call))
                   (try
                     (let [answer (apply f args)
                           formatted (printable (format-answer answer))]
                       (js/console.log (str "[storage] " call " => " formatted))
                       (swap! trace assoc index {:call call :answer formatted})
                       answer)
                     (catch :default error
                       (let [formatted (str "THREW " error)]
                         (js/console.log (str "[storage] " call " => " formatted))
                         (swap! trace assoc index {:call call :answer formatted}))
                       (throw error)))))
        wrapper (fn [& args] (invoke args))]
    (doseq [arity [0 1 2 3]]
      (gobj/set wrapper (str "cljs$core$IFn$_invoke$arity$" arity)
        (fn [& args] (invoke args))))
    wrapper))

(defn run-claim [sqlite3 claim]
  (let [oo1 (gobj/get sqlite3 "oo1")
        DB (gobj/get oo1 "DB")
        db (new DB ":memory:" "c")
        trace (atom [])
        original-make storage-sql/make
        original-execute storage-sql/execute!
        original-store storage-sql/store-impl
        original-restore storage-sql/restore-impl
        original-list storage-sql/list-impl
        original-delete storage-sql/delete-impl
        identity-answer (fn [answer] answer)
        connection-answer (fn [answer]
                            (if (identical? db answer)
                              {:sqlite-db ":memory:"}
                              answer))
        storage-answer (fn [storage] (printable-opts (:opts storage)))]
    (try
      (with-redefs [storage-sql/make
                    (tracer trace
                      (fn [[_ opts]] (str "(make db " (printable (printable-opts opts)) ")"))
                      original-make storage-answer)
                    storage-sql/execute!
                    (tracer trace
                      (fn [[_ sql]] (str "(execute! " (printable sql) ")"))
                      original-execute connection-answer)
                    storage-sql/store-impl
                    (tracer trace
                      (fn [[_ _ addr+data]] (str "(store-impl storage " (printable addr+data) ")"))
                      original-store connection-answer)
                    storage-sql/restore-impl
                    (tracer trace
                      (fn [[_ _ addr]] (str "(restore-impl storage " (printable addr) ")"))
                      original-restore identity-answer)
                    storage-sql/list-impl
                    (tracer trace
                      (fn [_] "(list-impl storage)")
                      original-list identity-answer)
                    storage-sql/delete-impl
                    (tracer trace
                      (fn [[_ _ addrs]] (str "(delete-impl storage " (printable addrs) ")"))
                      original-delete connection-answer)]
        (let [storage (storage-sql/make db (merge {:dbtype :sqlite} (:opts claim)))
              answer ((:run claim) storage)
              pass? (boolean ((:verify claim) answer))]
          (merge (select-keys claim [:id :title :code])
            {:answer (printable answer)
             :pass? pass?
             :status (if pass? "passed" "failed")
             :trace @trace})))
      (catch :default error
        (merge (select-keys claim [:id :title :code])
          {:answer (str "Error: " error)
           :error (str error)
           :pass? false
           :status "failed"
           :trace @trace}))
      (finally
        (.close db)))))

(defonce state
  (atom {:sqlite3 nil
         :sqlite-version nil
         :results {}
         :error nil}))

(declare run-one!)

(defn element [tag class-name text]
  (let [node (.createElement js/document tag)]
    (when class-name (set! (.-className node) class-name))
    (when text (set! (.-textContent node) text))
    node))

(defn append-section [parent title class-name text]
  (.appendChild parent (element "h3" nil title))
  (let [pre (element "pre" class-name nil)
        code (element "code" nil nil)
        highlight (gobj/get js/window "highlightClojure")]
    (if highlight
      (set! (.-innerHTML code) (highlight text))
      (set! (.-textContent code) text))
    (.appendChild pre code)
    (.appendChild parent pre)))

(defn result-for [claim]
  (get (:results @state) (:id claim)
    (merge (select-keys claim [:id :title :code])
      {:answer "Not evaluated."
       :pass? false
       :status "not-run"
       :trace []})))

(defn render-summary []
  (let [results (vals (:results @state))
        passed (count (filter :pass? results))
        failed (count (filter #(= "failed" (:status %)) results))
        status (cond
                 (:error @state) "failed"
                 (pos? failed) "failed"
                 (= (count claims) (count results)) "passed"
                 (seq results) "incomplete"
                 (:sqlite3 @state) "ready"
                 :else "loading")
        summary (.getElementById js/document "summary")
        summary-text (.getElementById js/document "summary-text")
        error (.getElementById js/document "error")]
    (.setAttribute summary "data-status" status)
    (set! (.-textContent summary-text)
      (str passed "/" (count claims) " claims passed"
        (when (pos? failed) (str " · " failed " failed"))
        (when (:error @state) " · SQLite initialization failed")))
    (set! (.-textContent error) (or (:error @state) ""))))

(defn render-claims []
  (let [container (.getElementById js/document "claims")
        ready? (boolean (:sqlite3 @state))]
    (set! (.-innerHTML container) "")
    (doseq [claim claims]
      (let [result (result-for claim)
            card (element "article" "claim" nil)
            header (element "div" "claim-header" nil)
            heading (element "h2" nil (:title claim))
            badge (element "span" (str "badge " (:status result)) (:status result))
            button (element "button" "run-claim" "Run claim")]
        (.setAttribute card "data-claim-id" (:id claim))
        (.setAttribute card "data-status" (:status result))
        (.setAttribute button "type" "button")
        (.setAttribute button "data-run-claim" (:id claim))
        (set! (.-disabled button) (not ready?))
        (.addEventListener button "click" (fn [_] (run-one! (:id claim))))
        (.appendChild header heading)
        (.appendChild header badge)
        (.appendChild header button)
        (.appendChild card header)
        (append-section card "Evaluated code" "code" (:code claim))
        (when (not= "not-run" (:status result))
          (append-section card "REPL answer" "answer" (:answer result))
          (append-section card "Function-call trace" "trace"
            (if (seq (:trace result))
              (apply str (map-indexed (fn [i call]
                                       (str (inc i) ". " (:call call) " => " (:answer call) "\n"))
                                     (:trace result)))
              "No storage calls recorded.")))
        (.appendChild container card)))))

(defn render []
  (render-summary)
  (render-claims)
  (let [button (.getElementById js/document "run-all")]
    (set! (.-disabled button) (not (boolean (:sqlite3 @state))))))

(defn run-one! [id]
  (when-let [sqlite3 (:sqlite3 @state)]
    (when-let [claim (first (filter #(= id (:id %)) claims))]
      (swap! state assoc-in [:results id] (run-claim sqlite3 claim))
      (render))))

(defn run-all! []
  (swap! state assoc :results {})
  (doseq [claim claims]
    (run-one! (:id claim))))

(defn report []
  {:sqliteVersion (:sqlite-version @state)
   :claims (mapv result-for claims)})

(defn install-api []
  (gobj/set js/window "datascriptStorageSqlExample"
    (clj->js {:getReport (fn [] (clj->js (report)))
              :getClaimIds (fn [] (clj->js (mapv :id claims)))})))

(defn init []
  (install-api)
  (.addEventListener (.getElementById js/document "run-all") "click" (fn [_] (run-all!)))
  (render)
  (if-let [init-fn (gobj/get js/window "sqlite3InitModule")]
    (-> (init-fn #js {:print (fn [] nil) :printErr (fn [] nil)})
      (.then (fn [sqlite3]
               (swap! state assoc
                 :sqlite3 sqlite3
                 :sqlite-version (gobj/get (gobj/get sqlite3 "version") "libVersion"))
               (render)
               (when (.includes (.-search (.-location js/window)) "autorun=1")
                 (run-all!))))
      (.catch (fn [error]
                (swap! state assoc :error (str error))
                (render))))
    (do
      (swap! state assoc :error "window.sqlite3InitModule was not found")
      (render))))
