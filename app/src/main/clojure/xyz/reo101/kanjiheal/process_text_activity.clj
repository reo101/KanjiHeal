(ns xyz.reo101.kanjiheal.process-text-activity
  (:require [clojure.string :as str])
  (:import android.app.Activity
           android.content.ActivityNotFoundException
           android.content.Intent
           android.net.Uri
           android.widget.Toast
           java.net.URLEncoder
           java.nio.charset.StandardCharsets))

(def ^:private kanjidamage-search-url
  "https://www.kanjidamage.com/kanji/search?q=")

(defn- selected-text [^Intent intent]
  (some-> intent
          (.getCharSequenceExtra Intent/EXTRA_PROCESS_TEXT)
          str
          str/trim
          not-empty))

(defn- search-uri ^Uri [^String text]
  (Uri/parse
    (str kanjidamage-search-url
         (URLEncoder/encode text StandardCharsets/UTF_8))))

(defn- toast! [^Activity activity ^String message]
  (.show (Toast/makeText activity message Toast/LENGTH_SHORT)))

(defn- open-kanjidamage! [^Activity activity ^String text]
  (let [intent (doto (Intent. Intent/ACTION_VIEW (search-uri text))
                 (.addCategory Intent/CATEGORY_BROWSABLE))]
    (.startActivity activity intent)))

(defn- handle-process-text! [^Activity activity ^Intent intent]
  (if-let [text (selected-text intent)]
    (try
      (open-kanjidamage! activity text)
      (catch ActivityNotFoundException _
        (toast! activity "No browser found for KanjiDamage lookup")))
    (toast! activity "No text received from selection"))
  (.finish activity))

(defn on-create [^Activity activity _saved-instance-state]
  (handle-process-text! activity (.getIntent activity)))

(defn on-new-intent [^Activity activity ^Intent intent]
  (handle-process-text! activity intent))
