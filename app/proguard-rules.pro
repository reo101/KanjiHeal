# Keep Clojure runtime core
-keep class clojure.** { *; }

# Keep the app's AOT-compiled namespaces and thin activity shim
-keep class xyz.reo101.kanjiheal.** { *; }

-dontwarn clojure.**
