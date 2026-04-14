pluginManagement {
    repositories {
        mavenLocal()
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        mavenLocal()
        google()
        mavenCentral()
        maven { url = uri("https://clojars.org/repo") }
    }
}

rootProject.name = "kanjiheal"
include(":app")

val depsDir = file("build/deps")

fun isShallowClone(dir: java.io.File): Boolean =
    java.io.File(dir, ".git/shallow").isFile

fun propagateLocalProperties(dir: java.io.File) {
    val src = file("local.properties")
    if (src.isFile) {
        java.io.File(dir, "local.properties").writeText(src.readText())
    }
}

fun ensureDep(name: String): java.io.File? {
    val dir = java.io.File(depsDir, name)
    val hasBuildFile = java.io.File(dir, "build.gradle.kts").isFile

    if (hasBuildFile && isShallowClone(dir)) {
        try {
            val proc = ProcessBuilder("git", "pull")
                .directory(dir)
                .redirectErrorStream(true)
                .start()
            proc.inputStream.bufferedReader().forEachLine { }
            proc.waitFor()
        } catch (_: Exception) {
        }

        val buildDir = java.io.File(dir, "build")
        if (buildDir.isDirectory) buildDir.deleteRecursively()
        propagateLocalProperties(dir)
        return dir
    }

    if (hasBuildFile) {
        propagateLocalProperties(dir)
        return dir
    }

    println("Cloning $name from https://github.com/clj-android/$name.git ...")
    return try {
        if (dir.isDirectory) dir.deleteRecursively()
        depsDir.mkdirs()
        val proc = ProcessBuilder(
            "git", "clone", "--depth", "1",
            "https://github.com/clj-android/$name.git",
            dir.absolutePath
        ).redirectErrorStream(true).start()

        proc.inputStream.bufferedReader().forEachLine { println("  $it") }
        if (proc.waitFor() == 0) {
            propagateLocalProperties(dir)
            dir
        } else {
            println("WARNING: failed to clone $name - falling back to published artifacts")
            null
        }
    } catch (_: Exception) {
        println("WARNING: could not clone $name - falling back to published artifacts")
        null
    }
}

ensureDep("android-clojure-plugin")?.let {
    pluginManagement { includeBuild(it) }
}

listOf("runtime-core", "runtime-repl", "neko", "clojure-patched").forEach { name ->
    ensureDep(name)?.let { includeBuild(it) }
}
