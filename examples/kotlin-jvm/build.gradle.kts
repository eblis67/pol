plugins {
    kotlin("jvm") version "2.4.21"
    application
}

// Same version as the library build (the repository's VERSION file, else the snapshot).
val polVersion = providers.gradleProperty("polVersion").orNull
    ?: file("../../VERSION").takeIf { it.exists() }?.readText()?.trim()?.takeIf { it.isNotEmpty() }
    ?: "1.2.0-SNAPSHOT"

dependencies {
    implementation("app.pol:pol-core:$polVersion")
}

kotlin { jvmToolchain(17) }
application { mainClass.set("HelloPolKt") }
