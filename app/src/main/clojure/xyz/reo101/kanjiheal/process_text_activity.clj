(ns xyz.reo101.kanjiheal.process-text-activity
  (:require [xyz.reo101.kanjiheal.process-text.anki :as anki]
            [xyz.reo101.kanjiheal.process-text.preview :as preview]
            [xyz.reo101.kanjiheal.process-text.selector :as selector]
            [xyz.reo101.kanjiheal.process-text.support :as support])
  (:import android.app.Activity
           android.content.ActivityNotFoundException
           android.content.Intent
           android.util.Log
           com.goodanser.clj_android.runtime.ClojureActivity))

(declare open-selection!)

(defn- open-ankidroid-or-preview! [^Activity activity ^String text]
  (if-let [preview-data (anki/lookup-ankidroid-preview activity text)]
    (do
      (preview/show-ankidroid-preview! activity text preview-data)
      :preview)
    (do
      (anki/open-ankidroid! activity text)
      :anki)))

(defn- complete-ankidroid-flow! [^Activity activity ^String text]
  (try
    (when (= :anki (open-ankidroid-or-preview! activity text))
      (support/finish! activity))
    (catch ActivityNotFoundException _
      (support/toast! activity "AnkiDroid browser is unavailable")
      (support/finish! activity))
    (catch Exception e
      (Log/e support/log-tag "Unexpected Anki lookup failure" e)
      (support/toast! activity "AnkiDroid is not installed")
      (support/finish! activity))))

(defn- request-preview-permissions! [^ClojureActivity activity ^String text]
  (let [request-code (.registerPermissionCallback
                       activity
                       (fn [callback-activity _permissions _grant-results]
                         (if (anki/ankidroid-db-permission-granted? callback-activity)
                           (complete-ankidroid-flow! callback-activity text)
                           (do
                             (support/toast! callback-activity
                                             "Allow AnkiDroid DB access for previews")
                             (support/finish! callback-activity)))))]
    (.requestPermissions activity
                         (into-array String (anki/missing-preview-permissions activity))
                         request-code)))

(defn- open-web-flow! [^Activity activity ^String text]
  (try
    (support/open-kanjidamage! activity text)
    (catch ActivityNotFoundException _
      (support/toast! activity "No browser found for KanjiDamage lookup"))
    (finally
      (support/finish! activity))))

(defn- open-selection! [^Activity activity ^String text]
  (cond
    (not (support/prefer-anki? activity))
    (open-web-flow! activity text)

    (and (support/previewable-card-filter? activity)
         (seq (anki/missing-preview-permissions activity)))
    (request-preview-permissions! activity text)

    :else
    (complete-ankidroid-flow! activity text))
  nil)

(defn- handle-process-text! [^Activity activity ^Intent intent]
  (if-let [text (support/selected-text intent)]
    (let [choices (support/kanji-choices text)]
      (case (count choices)
        0 (do
            (support/toast! activity "No kanji found in selection")
            (support/finish! activity))
        1 (open-selection! activity (first choices))
        (selector/show-kanji-selector! activity open-selection! text choices)))
    (do
      (support/toast! activity "No text received from selection")
      (support/finish! activity))))

(defn on-create [^Activity activity _saved-instance-state]
  (.setFinishOnTouchOutside activity true)
  (handle-process-text! activity (.getIntent activity)))

(defn on-new-intent [^Activity activity ^Intent intent]
  (.setIntent activity intent)
  (handle-process-text! activity intent))
