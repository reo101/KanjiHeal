plugins {
    id("com.android.application")
    id("com.goodanser.clj-android.android-clojure")
}

android {
    namespace = "xyz.reo101.kanjiheal"
    compileSdk = 35

    defaultConfig {
        applicationId = "xyz.reo101.kanjiheal"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

clojureOptions {
    warnOnReflection.set(true)
    replEnabled.set(false)
    dynamicCompilationEnabled.set(false)
}

dependencies {
    implementation("org.clojure:clojure:1.12.0")
    implementation("com.goodanser.clj-android:runtime-core:5.0.0-SNAPSHOT")
}
