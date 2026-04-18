(ns xyz.reo101.kanjiheal.process-text.support
  (:require [clojure.string :as str])
  (:import android.app.Activity
           android.content.Context
           android.content.Intent
           android.content.SharedPreferences
           android.content.pm.PackageManager
           android.net.Uri
           android.view.View
           android.view.ViewGroup
           android.view.ViewGroup$LayoutParams
           android.widget.LinearLayout$LayoutParams
           android.widget.Toast
           java.lang.Character$UnicodeScript
           java.net.URLEncoder
           java.nio.charset.StandardCharsets
           java.util.LinkedHashSet))

(def kanjidamage-search-url
  "https://www.kanjidamage.com/kanji/search?q=")

(def ^String log-tag
  "KanjiHeal")

(def ankidroid-package
  "com.ichi2.anki")

(def ankidroid-db-permission
  "com.ichi2.anki.permission.READ_WRITE_DATABASE")

(def anki-search-deck
  "日本語、放置::KanjiDamage")

(def anki-search-note
  "KanjiDamage")

(def anki-search-field
  "Kanji")

(def prefs-name
  "kanjiheal")

(def preferred-target-key
  "preferred-target")

(def preferred-card-filter-key
  "preferred-card-filter")

(def target-web
  "web")

(def target-anki
  "anki")

(def card-filter-any
  "any")

(def card-filter-write
  "write")

(def card-filter-read
  "read")

(def ankidroid-notes-uri
  "content://com.ichi2.anki.flashcards/notes")

(def preview-base-url
  "https://kanjiheal.invalid/")

(def preview-base-host
  "kanjiheal.invalid")

(def ankiconnect-media-authority
  "com.kamwithk.ankiconnectandroid.media")

(def kanji-grid-columns 3)

(def card-filter-button-ids
  {card-filter-any 1001
   card-filter-write 1002
   card-filter-read 1003})

(defn selected-text [^Intent intent]
  (some-> intent
          (.getCharSequenceExtra Intent/EXTRA_PROCESS_TEXT)
          str
          str/trim
          not-empty))

(defn search-uri ^Uri [^String text]
  (Uri/parse
    (str kanjidamage-search-url
         (URLEncoder/encode text StandardCharsets/UTF_8))))

(defn- kanji-code-point? [^long code-point]
  (= (Character$UnicodeScript/of (int code-point))
     Character$UnicodeScript/HAN))

(defn kanji-choices [^String text]
  (let [seen (LinkedHashSet.)]
    (loop [idx 0]
      (if (< idx (.length text))
        (let [code-point (.codePointAt text idx)]
          (when (kanji-code-point? code-point)
            (.add seen (String. (Character/toChars code-point))))
          (recur (+ idx (Character/charCount code-point))))
        (vec seen)))))

(defn toast! [^Context context ^String message]
  (.show (Toast/makeText context message Toast/LENGTH_SHORT)))

(defn open-kanjidamage! [^Activity activity ^String text]
  (let [intent (doto (Intent. Intent/ACTION_VIEW (search-uri text))
                 (.addCategory Intent/CATEGORY_BROWSABLE))]
    (.startActivity activity intent)))

(defn package-installed? [^Activity activity ^String package-name]
  (try
    (.getPackageInfo (.getPackageManager activity) package-name 0)
    true
    (catch Exception _
      false)))

(defn prefs [^Activity activity]
  (.getSharedPreferences activity prefs-name Context/MODE_PRIVATE))

(defn preferred-target [^Activity activity]
  (let [^SharedPreferences shared-prefs (prefs activity)]
    (.getString shared-prefs preferred-target-key target-web)))

(defn prefer-anki? [^Activity activity]
  (= target-anki (preferred-target activity)))

(defn set-preferred-target! [^Activity activity ^String target]
  (let [^SharedPreferences shared-prefs (prefs activity)]
    (doto (.edit shared-prefs)
      (.putString preferred-target-key target)
      (.apply))))

(defn preferred-card-filter [^Activity activity]
  (let [^SharedPreferences shared-prefs (prefs activity)]
    (.getString shared-prefs preferred-card-filter-key card-filter-any)))

(defn set-preferred-card-filter! [^Activity activity ^String card-filter]
  (let [^SharedPreferences shared-prefs (prefs activity)]
    (doto (.edit shared-prefs)
      (.putString preferred-card-filter-key card-filter)
      (.apply))))

(defn preferred-card-name [^Activity activity]
  (case (preferred-card-filter activity)
    "write" "Write"
    "read" "Read"
    nil))

(defn previewable-card-filter? [^Activity activity]
  (some? (preferred-card-name activity)))

(defn finish! [^Activity activity]
  (.finish activity))

(defn dp [^Activity activity amount]
  (let [density (-> activity .getResources .getDisplayMetrics (.-density))]
    (int (Math/round (* density amount)))))

(defn match-width-wrap-height []
  (LinearLayout$LayoutParams.
    ViewGroup$LayoutParams/MATCH_PARENT
    ViewGroup$LayoutParams/WRAP_CONTENT))

(defn with-top-margin [^LinearLayout$LayoutParams params margin]
  (.setMargins params 0 margin 0 0)
  params)

(defn add-views! [^ViewGroup parent & children]
  (doseq [child children]
    (.addView parent ^View child))
  parent)
