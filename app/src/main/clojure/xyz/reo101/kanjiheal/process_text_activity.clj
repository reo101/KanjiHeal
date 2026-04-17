(ns xyz.reo101.kanjiheal.process-text-activity
  (:require [clojure.string :as str])
  (:import android.app.Activity
           android.content.ActivityNotFoundException
           android.content.Context
           android.content.Intent
           android.content.res.ColorStateList
           android.graphics.Color
           android.net.Uri
           android.widget.CompoundButton$OnCheckedChangeListener
           android.view.View$OnClickListener
           android.view.ViewGroup$LayoutParams
           android.widget.Button
           android.widget.LinearLayout
           android.widget.LinearLayout$LayoutParams
           android.widget.ScrollView
           android.widget.Switch
           android.widget.TableLayout
           android.widget.TableRow
           android.widget.TableRow$LayoutParams
           android.widget.TextView
           android.widget.Toast
           java.io.BufferedInputStream
           java.io.ByteArrayOutputStream
           java.io.OutputStreamWriter
           java.net.HttpURLConnection
           java.net.ConnectException
           java.net.URLEncoder
           java.net.URL
           java.util.LinkedHashSet
           java.lang.Character$UnicodeScript
           java.nio.charset.StandardCharsets))

(def ^:private kanjidamage-search-url
  "https://www.kanjidamage.com/kanji/search?q=")

(def ^:private ankiconnect-url
  "http://127.0.0.1:8765/")

(def ^:private ankidroid-package
  "com.ichi2.anki")

(def ^:private ankiconnect-package
  "com.kamwithk.ankiconnectandroid")

(def ^:private anki-search-deck
  "日本語、放置::KanjiDamage")

(def ^:private anki-search-note
  "KanjiDamage")

(def ^:private anki-search-field
  "Kanji")

(def ^:private prefs-name
  "kanjiheal")

(def ^:private preferred-target-key
  "preferred-target")

(def ^:private target-web
  "web")

(def ^:private target-anki
  "anki")

(def ^:private kanji-grid-columns 3)

(declare finish!)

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

(defn- toast! [^Context context ^String message]
  (.show (Toast/makeText context message Toast/LENGTH_SHORT)))

(defn- toast-on-ui! [^Activity activity ^String message]
  (.runOnUiThread
    activity
    (reify Runnable
      (run [_]
        (toast! (.getApplicationContext activity) message)))))

(defn- finish-on-ui! [^Activity activity]
  (.runOnUiThread
    activity
    (reify Runnable
      (run [_]
        (finish! activity)))))

(defn- open-kanjidamage! [^Activity activity ^String text]
  (let [intent (doto (Intent. Intent/ACTION_VIEW (search-uri text))
                 (.addCategory Intent/CATEGORY_BROWSABLE))]
    (.startActivity activity intent)))

(defn- package-installed? [^Activity activity ^String package-name]
  (try
    (.getPackageInfo (.getPackageManager activity) package-name 0)
    true
    (catch Exception _
      false)))

(defn- launch-package! [^Activity activity ^String package-name]
  (when-let [intent (.getLaunchIntentForPackage (.getPackageManager activity) package-name)]
    (.startActivity activity intent)
    true))

(defn- preferred-target [^Activity activity]
  (.getString
    (.getSharedPreferences activity prefs-name Context/MODE_PRIVATE)
    preferred-target-key
    target-web))

(defn- prefer-anki? [^Activity activity]
  (= target-anki (preferred-target activity)))

(defn- set-preferred-target! [^Activity activity ^String target]
  (-> (.getSharedPreferences activity prefs-name Context/MODE_PRIVATE)
      .edit
      (.putString preferred-target-key target)
      .apply))

(defn- finish! [^Activity activity]
  (.finish activity))

(defn- json-escape [^String text]
  (-> text
      (str/replace "\\" "\\\\")
      (str/replace "\"" "\\\"")
      (str/replace "\b" "\\b")
      (str/replace "\f" "\\f")
      (str/replace "\n" "\\n")
      (str/replace "\r" "\\r")
      (str/replace "\t" "\\t")))

(defn- anki-search-query [^String text]
  (str "deck:" anki-search-deck
       " note:" anki-search-note
       " " anki-search-field ":" text))

(defn- ankiconnect-gui-browse-body [^String text]
  (str "{\"action\":\"guiBrowse\",\"version\":6,\"params\":{\"query\":\""
       (json-escape (anki-search-query text))
       "\"}}"))

(defn- read-stream ^String [stream]
  (with-open [in (BufferedInputStream. stream)
              out (ByteArrayOutputStream.)]
    (let [buffer (byte-array 4096)]
      (loop []
        (let [read-count (.read in buffer)]
          (when (pos? read-count)
            (.write out buffer 0 read-count)
            (recur)))))
    (.toString out (.name StandardCharsets/UTF_8))))

(defn- ankiconnect-request! ^String [^String body]
  (let [^HttpURLConnection conn (.openConnection (URL. ankiconnect-url))]
    (try
      (.setConnectTimeout conn 3000)
      (.setReadTimeout conn 3000)
      (.setRequestMethod conn "POST")
      (.setRequestProperty conn "Content-Type" "application/json")
      (.setDoOutput conn true)
      (with-open [writer (OutputStreamWriter. (.getOutputStream conn)
                                              StandardCharsets/UTF_8)]
        (.write writer body))
      (let [code (.getResponseCode conn)
            body-text (read-stream (if (<= 200 code 299)
                                     (.getInputStream conn)
                                     (.getErrorStream conn)))]
        (when (or (not (<= 200 code 299))
                  (and (str/includes? body-text "\"error\"")
                       (not (str/includes? body-text "\"error\":null"))))
          (throw (ex-info "AnkiConnect request failed"
                          {:code code :body body-text})))
        body-text)
      (finally
        (.disconnect conn)))))

(defn- open-anki-browser! [^Activity activity ^String text]
  (when-not (package-installed? activity ankidroid-package)
    (throw (ex-info "AnkiDroid is not installed" {:package ankidroid-package})))
  (when-not (package-installed? activity ankiconnect-package)
    (throw (ex-info "AnkiConnect Android is not installed" {:package ankiconnect-package})))
  (ankiconnect-request! (ankiconnect-gui-browse-body text)))

(defn- prompt-ankiconnect-setup! [^Activity activity]
  (.runOnUiThread
    activity
    (reify Runnable
      (run [_]
        (launch-package! activity ankiconnect-package)
        (toast! (.getApplicationContext activity)
                "Open AnkiConnect Android and press Start service")))))

(defn- open-anki-and-finish! [^Activity activity ^String text]
  (.start
    (Thread.
      (fn []
        (try
          (open-anki-browser! activity text)
          (finish-on-ui! activity)
          (catch ConnectException _
            (prompt-ankiconnect-setup! activity)
            (finish-on-ui! activity))
          (catch Exception _
            (toast-on-ui! activity "AnkiDroid lookup failed; check AnkiConnect setup")
            (finish-on-ui! activity)))))))

(defn- open-selection! [^Activity activity ^String text]
  (if (prefer-anki? activity)
    (open-anki-and-finish! activity text)
    (try
      (open-kanjidamage! activity text)
      (catch ActivityNotFoundException _
        (toast! activity "No browser found for KanjiDamage lookup"))
      (finally
        (finish! activity)))))

(defn- open-and-finish! [^Activity activity ^String text]
  (try
    (open-selection! activity text)
    (catch ActivityNotFoundException _
      (toast! activity "No browser found for KanjiDamage lookup")))
  nil)

(defn- dp [^Activity activity amount]
  (let [density (-> activity .getResources .getDisplayMetrics (.-density))]
    (int (Math/round (* density amount)))))

(defn- match-width-wrap-height []
  (LinearLayout$LayoutParams.
    ViewGroup$LayoutParams/MATCH_PARENT
    ViewGroup$LayoutParams/WRAP_CONTENT))

(defn- with-top-margin [^LinearLayout$LayoutParams params margin]
  (.setMargins params 0 margin 0 0)
  params)

(defn- title-view [^Activity activity]
  (doto (TextView. activity)
    (.setLayoutParams (match-width-wrap-height))
    (.setText "Choose kanji")
    (.setTextSize 20.0)))

(defn- selection-view [^Activity activity ^String text margin]
  (doto (TextView. activity)
    (.setLayoutParams
      (with-top-margin (match-width-wrap-height) margin))
    (.setText (str "From: " text))
    (.setTextSize 16.0)))

(defn- target-switch [^Activity activity margin]
  (doto (Switch. activity)
    (.setLayoutParams
      (with-top-margin (match-width-wrap-height) margin))
    (.setText "Open in AnkiDroid")
    (.setChecked (prefer-anki? activity))
    (.setOnCheckedChangeListener
      (reify CompoundButton$OnCheckedChangeListener
        (onCheckedChanged [_ _ is-checked]
          (set-preferred-target! activity (if is-checked target-anki target-web)))))))

(defn- table-layout-params [margin]
  (with-top-margin (match-width-wrap-height) margin))

(defn- grid-cell-params [margin]
  (doto (TableRow$LayoutParams.
          0
          ViewGroup$LayoutParams/WRAP_CONTENT
          1.0)
    (.setMargins 0 0 margin margin)))

(defn- choice-button [^Activity activity ^String choice margin]
  (doto (Button. activity)
    (.setLayoutParams (grid-cell-params margin))
    (.setMinHeight (dp activity 72))
    (.setText choice)
    (.setTextSize 24.0)
    (.setAllCaps false)
    (.setOnClickListener
      (reify View$OnClickListener
        (onClick [_ _]
          (open-and-finish! activity choice))))))

(defn- cancel-button [^Activity activity margin]
  (doto (Button. activity)
    (.setLayoutParams (table-layout-params margin))
    (.setText "Cancel")
    (.setTextColor (Color/parseColor "#FFFFFF"))
    (.setBackgroundTintList
      (ColorStateList/valueOf (Color/parseColor "#C62828")))
    (.setAllCaps false)
    (.setOnClickListener
      (reify View$OnClickListener
        (onClick [_ _]
          (finish! activity))))))

(defn- choice-row [^Activity activity row-choices spacing]
  (let [^TableRow row (TableRow. activity)]
    (doseq [choice row-choices]
      (.addView row (choice-button activity choice spacing)))
    row))

(defn- choices-grid [^Activity activity choices margin spacing]
  (let [^TableLayout grid (doto (TableLayout. activity)
                            (.setStretchAllColumns true)
                            (.setLayoutParams (table-layout-params margin)))]
    (doseq [row-choices (partition-all kanji-grid-columns choices)]
      (.addView grid (choice-row activity row-choices spacing)))
    grid))

(defn- selector-layout ^ScrollView [^Activity activity ^String text choices]
  (let [padding (dp activity 24)
        spacing (dp activity 12)
        ^LinearLayout container (doto (LinearLayout. activity)
                                  (.setOrientation LinearLayout/VERTICAL)
                                  (.setPadding padding padding padding padding))
        scroll-view (ScrollView. activity)]
    (.addView container (title-view activity))
    (.addView container (selection-view activity text spacing))
    (.addView container (target-switch activity spacing))
    (.addView container (choices-grid activity choices spacing spacing))
    (.addView container (cancel-button activity spacing))
    (.addView scroll-view container)
    scroll-view))

(defn- show-kanji-selector! [^Activity activity ^String text choices]
  (let [^ScrollView selector (selector-layout activity text choices)]
    (.setContentView activity selector)))

(defn- handle-process-text! [^Activity activity ^Intent intent]
  (if-let [text (selected-text intent)]
    (let [choices (kanji-choices text)]
      (case (count choices)
        0 (do
            (toast! activity "No kanji found in selection")
            (finish! activity))
        (show-kanji-selector! activity text choices)))
    (do
      (toast! activity "No text received from selection")
      (finish! activity))))

(defn on-create [^Activity activity _saved-instance-state]
  (.setFinishOnTouchOutside activity true)
  (handle-process-text! activity (.getIntent activity)))

(defn on-new-intent [^Activity activity ^Intent intent]
  (.setIntent activity intent)
  (handle-process-text! activity intent))
