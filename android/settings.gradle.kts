// Optional mirror for Google's Maven repository, for networks that cannot reach dl.google.com: set
// pol.googleMavenMirror=<url> in local.properties (git-ignored) or POL_GOOGLE_MAVEN_MIRROR in the environment.
val googleMirror: String? = run {
    val f = file("local.properties")
    val p = java.util.Properties().apply { if (f.exists()) f.inputStream().use { load(it) } }
    (p.getProperty("pol.googleMavenMirror") ?: System.getenv("POL_GOOGLE_MAVEN_MIRROR"))?.takeIf { it.isNotBlank() }
}

pluginManagement {
    repositories {
        val f = file("local.properties")
        val p = java.util.Properties().apply { if (f.exists()) f.inputStream().use { load(it) } }
        (p.getProperty("pol.googleMavenMirror") ?: System.getenv("POL_GOOGLE_MAVEN_MIRROR"))?.takeIf { it.isNotBlank() }?.let { maven(it) }
        // Optional mirror of Maven Central, tried first (CI uses Google's: Maven Central rate-limits shared runners).
        System.getenv("POL_MAVEN_CENTRAL_MIRROR")?.takeIf { it.isNotBlank() }?.let { maven(it) }
        google()
        gradlePluginPortal()
        mavenCentral()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        googleMirror?.let { maven(it) }
        System.getenv("POL_MAVEN_CENTRAL_MIRROR")?.takeIf { it.isNotBlank() }?.let { maven(it) }
        google()
        mavenCentral()
        maven("https://jitpack.io") {
            content { includeGroupByRegex("com\\.github\\.MuntashirAkon.*") }
        }
    }
}
rootProject.name = "Pol"
// -Ppol.libraryOnly=true (or POL_LIBRARY_ONLY=true) configures only the JVM library :core, so it builds and
// publishes without the Android SDK (JitPack, the "Kotlin library (JVM)" CI job, desktop developers).
val libraryOnly = (providers.gradleProperty("pol.libraryOnly").orNull ?: System.getenv("POL_LIBRARY_ONLY")) == "true"
if (libraryOnly) include(":core") else include(":app", ":helper", ":core", ":core-android", ":client")
