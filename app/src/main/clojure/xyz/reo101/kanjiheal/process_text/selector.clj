(ns xyz.reo101.kanjiheal.process-text.selector
  (:require [xyz.reo101.kanjiheal.process-text.support :as support])
  (:import android.app.Activity
           android.content.res.ColorStateList
           android.graphics.Color
           android.view.View$OnClickListener
           android.view.ViewGroup$LayoutParams
           android.widget.Button
           android.widget.CompoundButton$OnCheckedChangeListener
           android.widget.LinearLayout
           android.widget.LinearLayout$LayoutParams
           android.widget.RadioButton
           android.widget.RadioGroup
           android.widget.RadioGroup$OnCheckedChangeListener
           android.widget.ScrollView
           android.widget.Switch
           android.widget.TableLayout
           android.widget.TableRow
           android.widget.TableRow$LayoutParams
           android.widget.TextView))

(defn title-view [^Activity activity]
  (doto (TextView. activity)
    (.setLayoutParams (support/match-width-wrap-height))
    (.setText "Choose kanji")
    (.setTextSize 20.0)))

(defn selection-view [^Activity activity ^String text margin]
  (doto (TextView. activity)
    (.setLayoutParams
      (support/with-top-margin (support/match-width-wrap-height) margin))
    (.setText (str "From: " text))
    (.setTextSize 16.0)))

(defn target-switch [^Activity activity margin]
  (doto (Switch. activity)
    (.setLayoutParams
      (support/with-top-margin (support/match-width-wrap-height) margin))
    (.setText "Open in AnkiDroid")
    (.setChecked (support/prefer-anki? activity))
    (.setOnCheckedChangeListener
      (reify CompoundButton$OnCheckedChangeListener
        (onCheckedChanged [_ _ is-checked]
          (support/set-preferred-target! activity
                                         (if is-checked
                                           support/target-anki
                                           support/target-web)))))))

(defn card-filter-label [^Activity activity margin]
  (doto (TextView. activity)
    (.setLayoutParams
      (support/with-top-margin (support/match-width-wrap-height) margin))
    (.setText "Anki card type")
    (.setTextSize 15.0)))

(defn radio-button-layout-params []
  (LinearLayout$LayoutParams.
    0
    ViewGroup$LayoutParams/WRAP_CONTENT
    1.0))

(defn filter-button-id [^String card-filter]
  (get support/card-filter-button-ids
       card-filter
       (support/card-filter-button-ids support/card-filter-any)))

(defn card-filter-from-id [checked-id]
  (or (some (fn [[card-filter button-id]]
              (when (= checked-id button-id)
                card-filter))
            support/card-filter-button-ids)
      support/card-filter-any))

(defn card-filter-button
  [^Activity activity checked-filter ^String card-filter ^String label]
  (doto (RadioButton. activity)
    (.setId (filter-button-id card-filter))
    (.setLayoutParams (radio-button-layout-params))
    (.setText label)
    (.setChecked (= checked-filter card-filter))))

(defn card-filter-group [^Activity activity margin]
  (let [checked-filter (support/preferred-card-filter activity)
        buttons [(card-filter-button activity checked-filter support/card-filter-any "Any")
                 (card-filter-button activity checked-filter support/card-filter-write "Write")
                 (card-filter-button activity checked-filter support/card-filter-read "Read")]
        ^RadioGroup group (doto (RadioGroup. activity)
                            (.setLayoutParams
                              (support/with-top-margin
                                (support/match-width-wrap-height)
                                margin))
                            (.setOrientation RadioGroup/HORIZONTAL))]
    (apply support/add-views! group buttons)
    (doto group
      (.check (filter-button-id checked-filter))
      (.setOnCheckedChangeListener
        (reify RadioGroup$OnCheckedChangeListener
          (onCheckedChanged [_ _ checked-id]
            (support/set-preferred-card-filter! activity
                                                (card-filter-from-id checked-id))))))))

(defn table-layout-params [margin]
  (support/with-top-margin (support/match-width-wrap-height) margin))

(defn grid-cell-params [margin]
  (doto (TableRow$LayoutParams.
          0
          ViewGroup$LayoutParams/WRAP_CONTENT
          1.0)
    (.setMargins 0 0 margin margin)))

(defn choice-button [^Activity activity open-selection! ^String choice margin]
  (doto (Button. activity)
    (.setLayoutParams (grid-cell-params margin))
    (.setMinHeight (support/dp activity 72))
    (.setText choice)
    (.setTextSize 24.0)
    (.setAllCaps false)
    (.setOnClickListener
      (reify View$OnClickListener
        (onClick [_ _]
          (open-selection! activity choice))))))

(defn cancel-button [^Activity activity margin]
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
          (support/finish! activity))))))

(defn choice-row [^Activity activity open-selection! row-choices spacing]
  (let [^TableRow row (TableRow. activity)]
    (apply support/add-views! row
           (map #(choice-button activity open-selection! % spacing) row-choices))))

(defn choices-grid [^Activity activity open-selection! choices margin spacing]
  (let [^TableLayout grid (doto (TableLayout. activity)
                            (.setStretchAllColumns true)
                            (.setLayoutParams (table-layout-params margin)))]
    (apply support/add-views! grid
           (map #(choice-row activity open-selection! % spacing)
                (partition-all support/kanji-grid-columns choices)))))

(defn selector-layout ^ScrollView
  [^Activity activity open-selection! ^String text choices]
  (let [padding (support/dp activity 24)
        spacing (support/dp activity 12)
        ^LinearLayout container (doto (LinearLayout. activity)
                                  (.setOrientation LinearLayout/VERTICAL)
                                  (.setPadding padding padding padding padding))
        scroll-view (ScrollView. activity)]
    (support/add-views! container
                        (title-view activity)
                        (selection-view activity text spacing)
                        (target-switch activity spacing)
                        (card-filter-label activity spacing)
                        (card-filter-group activity (/ spacing 2))
                        (choices-grid activity open-selection! choices spacing spacing)
                        (cancel-button activity spacing))
    (doto scroll-view
      (.addView container))))

(defn show-kanji-selector! [^Activity activity open-selection! ^String text choices]
  (.setContentView activity (selector-layout activity open-selection! text choices)))
