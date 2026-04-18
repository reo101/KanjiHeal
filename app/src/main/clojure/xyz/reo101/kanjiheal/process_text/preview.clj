(ns xyz.reo101.kanjiheal.process-text.preview
  (:require [clojure.java.io :as io]
            [xyz.reo101.kanjiheal.process-text.anki :as anki]
            [xyz.reo101.kanjiheal.process-text.support :as support])
  (:import android.app.Activity
           android.content.ActivityNotFoundException
           android.content.ContentResolver
           android.content.Intent
           android.content.res.ColorStateList
           android.graphics.Color
           android.net.Uri
           android.util.Log
           android.view.ViewGroup$LayoutParams
           android.view.View$OnClickListener
           android.webkit.WebResourceRequest
           android.webkit.WebResourceResponse
           android.webkit.WebView
           android.webkit.WebViewClient
           android.widget.Button
           android.widget.LinearLayout
           android.widget.LinearLayout$LayoutParams
           android.widget.TextView
           java.io.ByteArrayInputStream
           java.io.ByteArrayOutputStream
           java.io.InputStream))

(declare preview-layout)

(defn preview-document [^String answer-html]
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

(defn button-layout-params []
  (LinearLayout$LayoutParams.
    0
    ViewGroup$LayoutParams/WRAP_CONTENT
    1.0))

(defn with-end-margin [^LinearLayout$LayoutParams params margin]
  (.setMargins params 0 0 (int margin) 0)
  params)

(defn preview-header [^Activity activity ^String text ^String card-name margin]
  (doto (TextView. activity)
    (.setLayoutParams
      (support/with-top-margin (support/match-width-wrap-height) margin))
    (.setText (str text " • " card-name))
    (.setTextSize 16.0)))

(defn preview-body-height [^Activity activity]
  (let [metrics (-> activity .getResources .getDisplayMetrics)
        screen-height (.-heightPixels metrics)
        target-height (int (* screen-height 0.35))
        min-height (support/dp activity 220)
        max-height (support/dp activity 360)]
    (int (-> target-height
             (max min-height)
             (min max-height)))))

(defn preview-body-layout-params [^Activity activity margin]
  (doto (LinearLayout$LayoutParams.
          (int ViewGroup$LayoutParams/MATCH_PARENT)
          (int (preview-body-height activity)))
    (.setMargins 0 margin 0 0)))

(defn read-bytes [^InputStream input-stream]
  (with-open [in input-stream
              out (ByteArrayOutputStream.)]
    (io/copy in out)
    (.toByteArray out)))

(defn web-response [mime-type bytes]
  (WebResourceResponse.
    mime-type
    nil
    (ByteArrayInputStream. bytes)))

(defn empty-web-response []
  (web-response "text/plain" (byte-array 0)))

(defn ankiconnect-media-uri ^Uri [^String asset-path]
  (Uri/parse
    (str "content://" support/ankiconnect-media-authority "/" asset-path)))

(defn request-asset-path [^WebResourceRequest request]
  (some-> request
          .getUrl
          .getEncodedPath
          (#(when-not (or (nil? %) (= "/" %)) %))
          (subs 1)))

(defn preview-asset-response [^Activity activity ^WebResourceRequest request]
  (if-let [asset-path (request-asset-path request)]
    (if (= "favicon.ico" asset-path)
      (empty-web-response)
      (try
        (let [^ContentResolver resolver (.getContentResolver activity)
              media-uri (ankiconnect-media-uri asset-path)
              mime-type (or (.getType resolver media-uri) "application/octet-stream")]
          (with-open [input-stream (.openInputStream resolver media-uri)]
            (if input-stream
              (->> input-stream
                   read-bytes
                   (web-response mime-type))
              (empty-web-response))))
        (catch Exception e
          (Log/w support/log-tag (str "Preview asset fetch failed for " asset-path) e)
          (empty-web-response))))
    (empty-web-response)))

(defn preview-body [^Activity activity ^String answer-html margin]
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
          (let [^Uri uri (.getUrl ^WebResourceRequest request)]
            (when (= support/preview-base-host (.getHost uri))
              (preview-asset-response activity request))))
        (shouldOverrideUrlLoading [^WebView _view ^WebResourceRequest request]
          (let [^Uri uri (.getUrl request)]
            (if (= support/preview-base-host (.getHost uri))
              false
              (do
                (try
                  (.startActivity activity
                                  (doto (Intent. Intent/ACTION_VIEW uri)
                                    (.addCategory Intent/CATEGORY_BROWSABLE)))
                  (catch ActivityNotFoundException _
                    (support/toast! activity "No app found for preview link")))
                true))))))
    (.loadDataWithBaseURL web-view
                          support/preview-base-url
                          (preview-document answer-html)
                          "text/html"
                          "utf-8"
                          nil)
    web-view))

(defn preview-action-row
  [^Activity activity ^String text margin ^String secondary-label secondary-action]
  (let [^LinearLayout row (doto (LinearLayout. activity)
                            (.setOrientation LinearLayout/HORIZONTAL)
                            (.setLayoutParams
                              (support/with-top-margin
                                (support/match-width-wrap-height)
                                margin)))
        ^Button open-button (doto (Button. activity)
                              (.setLayoutParams
                                (with-end-margin (button-layout-params) (/ margin 2)))
                              (.setText "Open in AnkiDroid")
                              (.setAllCaps false)
                              (.setOnClickListener
                                (reify View$OnClickListener
                                  (onClick [_ _]
                                    (try
                                      (anki/open-ankidroid! activity text)
                                      (catch ActivityNotFoundException _
                                        (support/toast! activity
                                                        "AnkiDroid browser is unavailable"))
                                      (finally
                                        (support/finish! activity)))))))
        ^Button secondary-button (doto (Button. activity)
                               (.setLayoutParams (button-layout-params))
                               (.setText secondary-label)
                               (.setAllCaps false)
                               (.setTextColor (Color/parseColor "#FFFFFF"))
                               (.setBackgroundTintList
                                 (ColorStateList/valueOf (Color/parseColor "#C62828")))
                               (.setOnClickListener
                                 (reify View$OnClickListener
                                   (onClick [_ _]
                                     (secondary-action activity)))))]
    (support/add-views! row open-button secondary-button)))

(defn preview-layout ^LinearLayout
  [^Activity activity ^String text {:keys [card-name answer]} secondary-label secondary-action]
  (let [padding (support/dp activity 24)
        spacing (support/dp activity 12)
        ^LinearLayout container (doto (LinearLayout. activity)
                                  (.setLayoutParams
                                    (LinearLayout$LayoutParams.
                                      ViewGroup$LayoutParams/MATCH_PARENT
                                      ViewGroup$LayoutParams/MATCH_PARENT))
                                  (.setOrientation LinearLayout/VERTICAL)
                                  (.setPadding padding padding padding padding))]
    (support/add-views! container
                        (doto (TextView. activity)
                          (.setLayoutParams (support/match-width-wrap-height))
                          (.setText "Anki preview")
                          (.setTextSize 20.0))
                        (preview-header activity text card-name spacing)
                        (preview-body activity answer spacing)
                        (preview-action-row activity text spacing
                                            secondary-label
                                            secondary-action))))

(defn show-ankidroid-preview!
  ([^Activity activity ^String text preview]
   (show-ankidroid-preview! activity text preview "Close" support/finish!))
  ([^Activity activity ^String text preview secondary-label secondary-action]
   (.setContentView activity
                    (preview-layout activity
                                    text
                                    preview
                                    secondary-label
                                    secondary-action))))
