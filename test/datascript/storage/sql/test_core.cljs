(ns datascript.storage.sql.test-core
  (:require
    [cljs.test :refer [deftest is testing async]]
    [datascript.storage.sql.core :as storage-sql]))

(defn call-store [storage addr+data]
  (storage-sql/store-impl (:datasource storage) (:opts storage) addr+data))

(defn call-restore [storage addr]
  (storage-sql/restore-impl (:datasource storage) (:opts storage) addr))

(defn call-list [storage]
  (storage-sql/list-impl (:datasource storage) (:opts storage)))

(defn call-delete [storage addrs]
  (storage-sql/delete-impl (:datasource storage) (:opts storage) addrs))

(defn test-storage-impl [storage]
  (testing "Store and restore a single segment"
    (let [addr 1000
          data {:level 0 :keys [[1 :name "Ivan" 1]]}]
      (call-store storage [[addr data]])
      (is (= data (call-restore storage addr)))))

  (testing "Store and restore multiple segments"
    (let [segments [[2000 {:level 0 :keys [[1 :name "Ivan" 1]]}]
                    [2001 {:level 0 :keys [[2 :name "Petr" 2]]}]
                    [2002 {:level 1 :keys [[1 :name "Ivan" 1]] :addresses [2000 2001]}]]]
      (call-store storage segments)
      (doseq [[addr data] segments]
        (is (= data (call-restore storage addr))))))

  (testing "List addresses returns all stored addresses"
    (let [addrs (call-list storage)]
      (is (>= (count addrs) 4))
      (is (every? integer? addrs))))

  (testing "Restore non-existent address returns nil"
    (is (nil? (call-restore storage 999999))))

  (testing "Delete removes segments"
    (let [addrs-before (call-list storage)
          to-delete    (take 2 addrs-before)]
      (call-delete storage to-delete)
      (let [addrs-after (call-list storage)]
        (is (= (- (count addrs-before) 2) (count addrs-after)))
        (is (every? #(not (contains? (set to-delete) %)) addrs-after)))))

  (testing "Overwrite existing address"
    (let [addr 3000
          data-v1 {:level 0 :keys [[1 :name "Ivan" 1]]}
          data-v2 {:level 0 :keys [[1 :name "Updated" 1]]}]
      (call-store storage [[addr data-v1]])
      (is (= data-v1 (call-restore storage addr)))
      (call-store storage [[addr data-v2]])
      (is (= data-v2 (call-restore storage addr))))))

(defn test-storage-binary [make-storage-fn]
  (testing "Binary serialization round-trip"
    (let [storage (make-storage-fn
                    {:freeze-bytes (fn [obj]
                                     (let [s (pr-str obj)]
                                       (js/Uint8Array. (map #(.charCodeAt % 0) s))))
                     :thaw-bytes  (fn [bytes]
                                    (let [s (apply str (map #(String/fromCharCode %) (array-seq bytes)))]
                                      (cljs.reader/read-string s)))})
          addr    4000
          data    {:level 0 :keys [[1 :name "Binary" 1]]}]
      (call-store storage [[addr data]])
      (is (= data (call-restore storage addr))))))
