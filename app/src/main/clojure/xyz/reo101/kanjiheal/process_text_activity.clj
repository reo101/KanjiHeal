(ns xyz.reo101.kanjiheal.process-text-activity
  (:require [clojure.java.io :as io]
            [clojure.string :as str])
  (:import android.app.Activity
           android.content.ActivityNotFoundException
           android.content.Context
           android.content.Intent
           android.content.pm.PackageManager
           android.database.Cursor
           android.content.res.ColorStateList
           android.graphics.Color
           android.net.Uri
           android.util.Log
           android.widget.CompoundButton$OnCheckedChangeListener
           android.widget.RadioButton
           android.widget.RadioGroup
           android.widget.RadioGroup$OnCheckedChangeListener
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
           android.webkit.WebView
           android.webkit.WebViewClient
           android.webkit.WebResourceResponse
           java.net.URLEncoder
           java.io.ByteArrayInputStream
           java.io.ByteArrayOutputStream
           java.util.LinkedHashSet
           java.lang.Character$UnicodeScript
           java.nio.charset.StandardCharsets))

(def ^:private kanjidamage-search-url
  "https://www.kanjidamage.com/kanji/search?q=")

(def ^String ^:private log-tag
  "KanjiHeal")

(def ^:private ankidroid-package
  "com.ichi2.anki")

(def ^:private ankidroid-db-permission
  "com.ichi2.anki.permission.READ_WRITE_DATABASE")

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

(def ^:private preferred-card-filter-key
  "preferred-card-filter")

(def ^:private target-web
  "web")

(def ^:private target-anki
  "anki")

(def ^:private card-filter-any
  "any")

(def ^:private card-filter-write
  "write")

(def ^:private card-filter-read
  "read")

(def ^:private ankidroid-notes-uri
  "content://com.ichi2.anki.flashcards/notes")

(def ^:private preview-base-url
  "https://kanjiheal.invalid/")

(def ^:private preview-base-host
  "kanjiheal.invalid")

(def ^:private ankiconnect-media-authority
  "com.kamwithk.ankiconnectandroid.media")

(def ^:private kanji-grid-columns 3)

(declare finish! dp match-width-wrap-height with-top-margin open-ankidroid-or-preview!)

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

(defn- preferred-card-filter [^Activity activity]
  (.getString
    (.getSharedPreferences activity prefs-name Context/MODE_PRIVATE)
    preferred-card-filter-key
    card-filter-any))

(defn- set-preferred-card-filter! [^Activity activity ^String card-filter]
  (-> (.getSharedPreferences activity prefs-name Context/MODE_PRIVATE)
      .edit
      (.putString preferred-card-filter-key card-filter)
      .apply))

(defn- finish! [^Activity activity]
  (.finish activity))

(defn- ^String anki-card-filter-term [^Activity activity]
  (case (preferred-card-filter activity)
    "write" " card:Write"
    "read" " card:Read"
    ""))

(defn- ^String anki-search-query [^Activity activity ^String text]
  (let [card-filter-suffix (anki-card-filter-term activity)]
    (str "deck:" anki-search-deck
         " note:" anki-search-note
         " " anki-search-field ":" text
         card-filter-suffix)))

(defn- preferred-card-name [^Activity activity]
  (case (preferred-card-filter activity)
    "write" "Write"
    "read" "Read"
    nil))

(defn- previewable-card-filter? [^Activity activity]
  (some? (preferred-card-name activity)))

(defn- ankidroid-browser-uri ^Uri [^Activity activity ^String text]
  (Uri/parse
    (str "anki://x-callback-url/browser?search="
         (URLEncoder/encode (anki-search-query activity text) StandardCharsets/UTF_8))))

(defn- ankidroid-db-permission-granted? [^Activity activity]
  (= PackageManager/PERMISSION_GRANTED
     (.checkSelfPermission activity ankidroid-db-permission)))

(defn- cursor-string [^Cursor cursor ^String column-name]
  (let [column-index (.getColumnIndex cursor column-name)]
    (when (<= 0 column-index)
      (.getString cursor column-index))))

(defn- lookup-ankidroid-preview [^Activity activity ^String text]
  (when (and (previewable-card-filter? activity)
             (ankidroid-db-permission-granted? activity))
    (let [query (str "deck:" anki-search-deck
                     " note:" anki-search-note
                     " " anki-search-field ":" text)
          preferred-name (preferred-card-name activity)
          resolver (.getContentResolver activity)]
      (with-open [^Cursor note-cursor (.query resolver
                                              (Uri/parse ankidroid-notes-uri)
                                              (into-array String ["_id"])
                                              query
                                              nil
                                              nil)]
        (when (and note-cursor (.moveToFirst note-cursor))
          (let [note-id (cursor-string note-cursor "_id")
                cards-uri (Uri/parse (str ankidroid-notes-uri "/" note-id "/cards"))]
            (when note-id
              (with-open [^Cursor card-cursor (.query resolver
                                                      cards-uri
                                                      nil
                                                      nil
                                                      nil
                                                      nil)]
                (loop []
                  (when (and card-cursor (.moveToNext card-cursor))
                    (let [card-name (cursor-string card-cursor "card_name")]
                      (if (= preferred-name card-name)
                        {:card-name card-name
                         :answer (cursor-string card-cursor "answer")}
                        (recur)))))))))))))

(defn- open-ankidroid! [^Activity activity ^String text]
  (when-not (package-installed? activity ankidroid-package)
    (throw (ex-info "AnkiDroid is not installed" {:package ankidroid-package})))
  (let [uri (ankidroid-browser-uri activity text)
        intent (doto (Intent. Intent/ACTION_VIEW uri)
                 (.addCategory Intent/CATEGORY_BROWSABLE)
                 (.setPackage ankidroid-package))]
    (Log/i log-tag (str "Opening AnkiDroid uri=" uri))
    (.startActivity activity intent)))

(defn- missing-preview-permissions [^Activity activity]
  (cond-> []
    (not (ankidroid-db-permission-granted? activity))
    (conj ankidroid-db-permission)))

(defn- preview-document [^String answer-html]
  (str "<!doctype html><html><head>"
       "<meta charset=\"utf-8\">"
       "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
       "<style>"
       "body{margin:0;color:#e8e8ea;background:#202026;font:15px sans-serif;line-height:1.45;}"
       "img{max-width:100%;height:auto;}"
       "a{color:#8ab4ff;}"
       "table{max-width:100%;border-collapse:collapse;}"
       "td,th{vertical-align:top;padding:0.2rem 0.3rem;}"
       ".cardcontainer{padding:0;}"
       "</style>"
       "</head><body>"
       answer-html
       "</body></html>"))

(defn- button-layout-params [margin]
  (LinearLayout$LayoutParams.
    0
    ViewGroup$LayoutParams/WRAP_CONTENT
    1.0))

(defn- with-end-margin [^LinearLayout$LayoutParams params margin]
  (.setMargins params 0 0 (int margin) 0)
  params)

(defn- preview-header [^Activity activity ^String text ^String card-name margin]
  (doto (TextView. activity)
    (.setLayoutParams
      (with-top-margin (match-width-wrap-height) margin))
    (.setText (str text " • " card-name))
    (.setTextSize 16.0)))

(defn- preview-body-height [^Activity activity]
  (let [metrics (-> activity .getResources .getDisplayMetrics)
        screen-height (.-heightPixels metrics)
        target-height (int (* screen-height 0.35))
        min-height (dp activity 220)
        max-height (dp activity 360)]
    (int (-> target-height
             (max min-height)
             (min max-height)))))

(defn- preview-body-layout-params [^Activity activity margin]
  (doto (LinearLayout$LayoutParams.
          ViewGroup$LayoutParams/MATCH_PARENT
          (preview-body-height activity))
    (.setMargins 0 margin 0 0)))

(defn- read-bytes [input-stream]
  (with-open [in input-stream
              out (ByteArrayOutputStream.)]
    (io/copy in out)
    (.toByteArray out)))

(defn- empty-web-response []
  (WebResourceResponse.
    "text/plain"
    "utf-8"
    (ByteArrayInputStream. (byte-array 0))))

(defn- ankiconnect-media-uri ^Uri [^String asset-path]
  (Uri/parse
    (str "content://" ankiconnect-media-authority "/" asset-path)))

(defn- preview-asset-response [^Activity activity request]
  (let [uri (.getUrl request)
        encoded-path (.getEncodedPath uri)]
    (if (or (nil? encoded-path) (= "/" encoded-path))
      (empty-web-response)
      (try
        (let [asset-path (subs encoded-path 1)
              resolver (.getContentResolver activity)]
          (if (= "favicon.ico" asset-path)
            (empty-web-response)
            (let [media-uri (ankiconnect-media-uri asset-path)
                  mime-type (or (.getType resolver media-uri) "application/octet-stream")]
              (with-open [input-stream (.openInputStream resolver media-uri)]
                (if input-stream
                  (WebResourceResponse.
                    mime-type
                    nil
                    (ByteArrayInputStream. (read-bytes input-stream)))
                  (empty-web-response))))))
        (catch Exception e
          (Log/w log-tag (str "Preview asset fetch failed for " encoded-path) e)
          (empty-web-response))))))

(defn- preview-body [^Activity activity ^String text ^String answer-html margin]
  (let [^WebView web-view (WebView. activity)
        settings (.getSettings web-view)]
    (.setLayoutParams web-view (preview-body-layout-params activity margin))
    (.setBackgroundColor web-view (Color/parseColor "#202026"))
    (.setJavaScriptEnabled settings false)
    (.setDomStorageEnabled settings false)
    (.setAllowFileAccess settings false)
    (.setAllowContentAccess settings true)
    (.setLoadsImagesAutomatically settings true)
    (.setLoadWithOverviewMode settings true)
    (.setUseWideViewPort settings true)
    (.setWebViewClient
      web-view
      (proxy [WebViewClient] []
        (shouldInterceptRequest [_view request]
          (let [uri (.getUrl request)]
            (when (= preview-base-host (.getHost uri))
              (preview-asset-response activity request))))
        (shouldOverrideUrlLoading [^WebView _view request]
          (let [uri (.getUrl request)]
            (if (= preview-base-host (.getHost uri))
              false
              (do
                (try
                  (.startActivity activity
                                  (doto (Intent. Intent/ACTION_VIEW uri)
                                    (.addCategory Intent/CATEGORY_BROWSABLE)))
                  (catch ActivityNotFoundException _
                    (toast! activity "No app found for preview link")))
                true))))))
    (.loadDataWithBaseURL web-view
                          preview-base-url
                          (preview-document answer-html)
                          "text/html"
                          "utf-8"
                          nil)
    web-view))

(defn- preview-action-row [^Activity activity ^String text margin]
  (let [^LinearLayout row (doto (LinearLayout. activity)
                            (.setOrientation LinearLayout/HORIZONTAL)
                            (.setLayoutParams
                              (with-top-margin (match-width-wrap-height) margin)))
        ^Button open-button (doto (Button. activity)
                              (.setLayoutParams
                                (with-end-margin (button-layout-params margin) (/ margin 2)))
                              (.setText "Open in AnkiDroid")
                              (.setAllCaps false)
                              (.setOnClickListener
                                (reify View$OnClickListener
                                  (onClick [_ _]
                                    (try
                                      (open-ankidroid! activity text)
                                      (catch ActivityNotFoundException _
                                        (toast! activity "AnkiDroid browser is unavailable"))
                                      (finally
                                     (finish! activity)))))))
        ^Button close-button (doto (Button. activity)
                               (.setLayoutParams (button-layout-params 0))
                               (.setText "Close")
                               (.setAllCaps false)
                               (.setTextColor (Color/parseColor "#FFFFFF"))
                               (.setBackgroundTintList
                                 (ColorStateList/valueOf (Color/parseColor "#C62828")))
                               (.setOnClickListener
                                 (reify View$OnClickListener
                                   (onClick [_ _]
                                     (finish! activity)))))]
    (.addView row open-button)
    (.addView row close-button)
    row))

(defn- preview-layout ^LinearLayout [^Activity activity ^String text {:keys [card-name answer]}]
  (let [padding (dp activity 24)
        spacing (dp activity 12)
        ^LinearLayout container (doto (LinearLayout. activity)
                                  (.setLayoutParams
                                    (LinearLayout$LayoutParams.
                                      ViewGroup$LayoutParams/MATCH_PARENT
                                      ViewGroup$LayoutParams/MATCH_PARENT))
                                  (.setOrientation LinearLayout/VERTICAL)
                                  (.setPadding padding padding padding padding))]
    (.addView container (doto (TextView. activity)
                          (.setLayoutParams (match-width-wrap-height))
                          (.setText "Anki preview")
                          (.setTextSize 20.0)))
    (.addView container (preview-header activity text card-name spacing))
    (.addView container (preview-body activity text answer spacing))
    (.addView container (preview-action-row activity text spacing))
    container))

(defn- show-ankidroid-preview! [^Activity activity ^String text preview]
  (.setContentView activity (preview-layout activity text preview)))

(defn- open-ankidroid-or-preview! [^Activity activity ^String text]
  (if-let [preview (lookup-ankidroid-preview activity text)]
    (show-ankidroid-preview! activity text preview)
    (do
      (open-ankidroid! activity text)
      (finish! activity))))

(defn- request-preview-permissions! [^Activity activity ^String text]
  (let [request-code (.registerPermissionCallback
                       activity
                       (fn [callback-activity _permissions _grant-results]
                         (if (ankidroid-db-permission-granted? callback-activity)
                           (try
                             (open-ankidroid-or-preview! callback-activity text)
                             (catch ActivityNotFoundException _
                               (toast! callback-activity "AnkiDroid browser is unavailable"))
                             (catch Exception e
                               (Log/e log-tag "Unexpected Anki lookup failure" e)
                               (toast! callback-activity "AnkiDroid lookup failed"))
                             (finally
                               (when-not (lookup-ankidroid-preview callback-activity text)
                                 (finish! callback-activity))))
                           (do
                             (toast! callback-activity "Allow AnkiDroid DB access for previews")
                             (finish! callback-activity)))))]
    (.requestPermissions activity
                         (into-array String (missing-preview-permissions activity))
                         request-code)))

(defn- open-selection! [^Activity activity ^String text]
  (if (prefer-anki? activity)
    (if (and (previewable-card-filter? activity)
             (seq (missing-preview-permissions activity)))
      (request-preview-permissions! activity text)
      (try
        (open-ankidroid-or-preview! activity text)
        (catch ActivityNotFoundException _
          (toast! activity "AnkiDroid browser is unavailable")
          (finish! activity))
        (catch Exception e
          (Log/e log-tag "Unexpected Anki lookup failure" e)
          (toast! activity "AnkiDroid is not installed")
          (finish! activity))))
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

(defn- card-filter-label [^Activity activity margin]
  (doto (TextView. activity)
    (.setLayoutParams
      (with-top-margin (match-width-wrap-height) margin))
    (.setText "Anki card type")
    (.setTextSize 15.0)))

(defn- radio-button-layout-params []
  (LinearLayout$LayoutParams.
    0
    ViewGroup$LayoutParams/WRAP_CONTENT
    1.0))

(defn- filter-button-id [^String card-filter]
  (case card-filter
    "write" 1002
    "read" 1003
    1001))

(defn- card-filter-from-id [checked-id]
  (cond
    (= checked-id 1002) card-filter-write
    (= checked-id 1003) card-filter-read
    :else card-filter-any))

(defn- card-filter-button [^Activity activity checked-filter ^String card-filter ^String label]
  (doto (RadioButton. activity)
    (.setId (filter-button-id card-filter))
    (.setLayoutParams (radio-button-layout-params))
    (.setText label)
    (.setChecked (= checked-filter card-filter))))

(defn- card-filter-group [^Activity activity margin]
  (let [checked-filter (preferred-card-filter activity)]
    (doto (RadioGroup. activity)
      (.setLayoutParams
        (with-top-margin (match-width-wrap-height) margin))
      (.setOrientation RadioGroup/HORIZONTAL)
      (.addView (card-filter-button activity checked-filter card-filter-any "Any"))
      (.addView (card-filter-button activity checked-filter card-filter-write "Write"))
      (.addView (card-filter-button activity checked-filter card-filter-read "Read"))
      (.check (filter-button-id checked-filter))
      (.setOnCheckedChangeListener
        (reify RadioGroup$OnCheckedChangeListener
          (onCheckedChanged [_ _ checked-id]
            (set-preferred-card-filter! activity
                                        (card-filter-from-id checked-id))))))))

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
    (.addView container (card-filter-label activity spacing))
    (.addView container (card-filter-group activity (/ spacing 2)))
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
        1 (open-and-finish! activity (first choices))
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
