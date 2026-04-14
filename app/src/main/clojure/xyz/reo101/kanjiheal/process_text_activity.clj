(ns xyz.reo101.kanjiheal.process-text-activity
  (:require [clojure.string :as str])
  (:import android.app.Activity
           android.content.ActivityNotFoundException
           android.content.Intent
           android.content.res.ColorStateList
           android.graphics.Color
           android.net.Uri
           android.view.View$OnClickListener
           android.view.ViewGroup$LayoutParams
           android.widget.Button
           android.widget.LinearLayout
           android.widget.LinearLayout$LayoutParams
           android.widget.ScrollView
           android.widget.TableLayout
           android.widget.TableRow
           android.widget.TableRow$LayoutParams
           android.widget.TextView
           android.widget.Toast
           java.net.URLEncoder
           java.util.LinkedHashSet
           java.lang.Character$UnicodeScript
           java.nio.charset.StandardCharsets))

(def ^:private kanjidamage-search-url
  "https://www.kanjidamage.com/kanji/search?q=")

(def ^:private kanji-grid-columns 3)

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
