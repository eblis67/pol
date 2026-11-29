// A separate Gradle build that uses the published library, as any JVM project would.
// Publish it locally first: cd ../../android && ./gradlew -Ppol.libraryOnly=true :core:publishToMavenLocal
// POL_MAVEN_CENTRAL_MIRROR (optional): a mirror of Maven Central tried first, as the repository's CI does.
val centralMirror: String? = System.getenv("POL_MAVEN_CENTRAL_MIRROR")?.takeIf { it.isNotBlank() }
pluginManagement {
    repositories {
        System.getenv("POL_MAVEN_CENTRAL_MIRROR")?.takeIf { it.isNotBlank() }?.let { maven(it) }
        gradlePluginPortal(); mavenCentral()
    }
}
dependencyResolutionManagement {
    repositories {
        mavenLocal()
        centralMirror?.let { maven(it) }
        mavenCentral()
        maven("https://jitpack.io") // for a released version: app.pol:pol-core:<tag>
    }
}
rootProject.name = "tether-hello-jvm"
