(ns xyz.reo101.kanjiheal.process-text-activity
  (:require [clojure.string :as str])
  (:import android.app.Activity
           android.app.AlertDialog$Builder
           android.content.ActivityNotFoundException
           android.content.DialogInterface
           android.content.DialogInterface$OnCancelListener
           android.content.DialogInterface$OnClickListener
           android.content.Intent
           android.net.Uri
           android.widget.Toast
           java.net.URLEncoder
           java.util.LinkedHashSet
           java.lang.Character$UnicodeScript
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

(defn- kanji-code-point? [^long code-point]
  (= (Character$UnicodeScript/of (int code-point))
     Character$UnicodeScript/HAN))

(defn- kanji-choices [^String text]
  (let [seen (LinkedHashSet.)]
    (loop [idx 0]
      (if (< idx (.length text))
        (let [code-point (.codePointAt text idx)]
          (when (kanji-code-point? code-point)
            (.add seen (String. (Character/toChars code-point))))
          (recur (+ idx (Character/charCount code-point))))
        (vec seen)))))

(defn- toast! [^Activity activity ^String message]
  (.show (Toast/makeText activity message Toast/LENGTH_SHORT)))

(defn- open-kanjidamage! [^Activity activity ^String text]
  (let [intent (doto (Intent. Intent/ACTION_VIEW (search-uri text))
                 (.addCategory Intent/CATEGORY_BROWSABLE))]
    (.startActivity activity intent)))

(defn- finish! [^Activity activity]
  (.finish activity))

(defn- open-and-finish! [^Activity activity ^String text]
  (try
    (open-kanjidamage! activity text)
    (catch ActivityNotFoundException _
      (toast! activity "No browser found for KanjiDamage lookup")))
  (finish! activity))

(defn- show-kanji-selector! [^Activity activity ^String text choices]
  (let [^"[Ljava.lang.CharSequence;" items (into-array CharSequence choices)
        ^DialogInterface$OnClickListener on-click
        (reify DialogInterface$OnClickListener
          (onClick [_ _ which]
            (open-and-finish! activity (nth choices which))))
        ^DialogInterface$OnCancelListener on-cancel
        (reify DialogInterface$OnCancelListener
          (onCancel [_ _]
            (finish! activity)))
        ^AlertDialog$Builder builder (AlertDialog$Builder. activity)]
    (.setTitle builder "Choose kanji")
    (.setMessage builder text)
    (.setItems builder items on-click)
    (.setOnCancelListener builder on-cancel)
    (.show builder)))

(defn- handle-process-text! [^Activity activity ^Intent intent]
  (if-let [text (selected-text intent)]
    (let [choices (kanji-choices text)]
      (case (count choices)
        0 (do
            (toast! activity "No kanji found in selection")
            (finish! activity))
        1 (open-and-finish! activity (first choices))
        (show-kanji-selector! activity text choices)))
    (do
      (toast! activity "No text received from selection")
      (finish! activity))))

(defn on-create [^Activity activity _saved-instance-state]
  (handle-process-text! activity (.getIntent activity)))

(defn on-new-intent [^Activity activity ^Intent intent]
  (handle-process-text! activity intent))
