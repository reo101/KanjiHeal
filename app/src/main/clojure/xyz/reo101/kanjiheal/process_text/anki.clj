(ns xyz.reo101.kanjiheal.process-text.anki
  (:require [xyz.reo101.kanjiheal.process-text.support :as support])
  (:import android.app.Activity
           android.content.ContentResolver
           android.content.Intent
           android.content.pm.PackageManager
           android.database.Cursor
           android.net.Uri
           android.util.Log
           java.net.URLEncoder
           java.nio.charset.StandardCharsets))

(defn anki-card-filter-term [^Activity activity]
  (case (support/preferred-card-filter activity)
    "write" " card:Write"
    "read" " card:Read"
    ""))

(defn anki-search-query [^Activity activity ^String text]
  (let [card-filter-suffix (anki-card-filter-term activity)]
    (str "deck:" support/anki-search-deck
         " note:" support/anki-search-note
         " " support/anki-search-field ":" text
         card-filter-suffix)))

(defn ankidroid-browser-uri ^Uri [^Activity activity ^String text]
  (let [^String query (anki-search-query activity text)]
    (Uri/parse
      (str "anki://x-callback-url/browser?search="
           (URLEncoder/encode query StandardCharsets/UTF_8)))))

(defn ankidroid-db-permission-granted? [^Activity activity]
  (= PackageManager/PERMISSION_GRANTED
     (.checkSelfPermission activity support/ankidroid-db-permission)))

(defn cursor-string [^Cursor cursor ^String column-name]
  (let [column-index (.getColumnIndex cursor column-name)]
    (when (<= 0 column-index)
      (.getString cursor column-index))))

(defn cursor-some [^Cursor cursor f]
  (when cursor
    (loop [moved? (.moveToFirst cursor)]
      (when moved?
        (or (f cursor)
            (recur (.moveToNext cursor)))))))

(defn ankidroid-note-query [^String text]
  (str "deck:" support/anki-search-deck
       " note:" support/anki-search-note
       " " support/anki-search-field ":" text))

(defn ankidroid-cards-uri ^Uri [^String note-id]
  (Uri/parse (str support/ankidroid-notes-uri "/" note-id "/cards")))

(defn matching-card-preview
  [^ContentResolver resolver ^String note-id ^String preferred-name]
  (with-open [^Cursor card-cursor (.query resolver
                                          (ankidroid-cards-uri note-id)
                                          nil
                                          nil
                                          nil
                                          nil)]
    (cursor-some
      card-cursor
      (fn [^Cursor cursor]
        (let [card-name (cursor-string cursor "card_name")]
          (when (= preferred-name card-name)
            {:card-name card-name
             :answer (cursor-string cursor "answer")}))))))

(defn lookup-ankidroid-preview [^Activity activity ^String text]
  (when (and (support/previewable-card-filter? activity)
             (ankidroid-db-permission-granted? activity))
    (let [query (ankidroid-note-query text)
          preferred-name (support/preferred-card-name activity)
          ^ContentResolver resolver (.getContentResolver activity)]
      (with-open [^Cursor note-cursor (.query resolver
                                              (Uri/parse support/ankidroid-notes-uri)
                                              (into-array String ["_id"])
                                              query
                                              nil
                                              nil)]
        (when-let [note-id (cursor-some note-cursor #(cursor-string % "_id"))]
          (matching-card-preview resolver note-id preferred-name))))))

(defn open-ankidroid! [^Activity activity ^String text]
  (when-not (support/package-installed? activity support/ankidroid-package)
    (throw (ex-info "AnkiDroid is not installed"
                    {:package support/ankidroid-package})))
  (let [uri (ankidroid-browser-uri activity text)
        intent (doto (Intent. Intent/ACTION_VIEW uri)
                 (.addCategory Intent/CATEGORY_BROWSABLE)
                 (.setPackage support/ankidroid-package))]
    (Log/i support/log-tag (str "Opening AnkiDroid uri=" uri))
    (.startActivity activity intent)))

(defn missing-preview-permissions [^Activity activity]
  (cond-> []
    (not (ankidroid-db-permission-granted? activity))
    (conj support/ankidroid-db-permission)))
