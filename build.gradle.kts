plugins {
    id("com.android.application") version "8.9.0" apply false
    id("com.goodanser.clj-android.android-clojure") version "0.5.0-SNAPSHOT" apply false
}

abstract class PreferJar : AttributeDisambiguationRule<String> {
    override fun execute(details: MultipleCandidatesDetails<String>) {
        if ("jar" in details.candidateValues) {
            details.closestMatch("jar")
        }
    }
}

allprojects {
    dependencies {
        attributesSchema {
            attribute(Attribute.of("artifactType", String::class.java)) {
                disambiguationRules.add(PreferJar::class.java)
            }
        }
    }
}

tasks.register<Delete>("clean") {
    delete(rootProject.layout.buildDirectory, file("build/deps"))
}

tasks.register("publishDepsToMavenLocal") {
    group = "publishing"
    description = "Build and publish all clj-android dependencies to Maven local"
    doLast {
        val depsDir = file("build/deps")
        val order = listOf(
            "clojure-patched",
            "android-clojure-plugin",
            "runtime-core",
            "neko",
            "runtime-repl"
        )

        for (name in order) {
            val dir = File(depsDir, name)
            if (!dir.isDirectory) {
                logger.warn("Skipping $name - not found in build/deps/")
                continue
            }

            logger.lifecycle("Publishing $name to Maven local...")
            val proc = ProcessBuilder("./gradlew", "clean", "publishToMavenLocal")
                .directory(dir)
                .inheritIO()
                .start()

            val exitCode = proc.waitFor()
            if (exitCode != 0) {
                throw GradleException("publishToMavenLocal failed for $name (exit $exitCode)")
            }
        }
    }
}
