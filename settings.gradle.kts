// ARCH-ICOM macOS desktop port (Compose Multiplatform / JVM).
pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
        google()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        maven("https://repo1.maven.org/maven2")
        maven("https://maven-central.storage-download.googleapis.com/maven2")
        mavenCentral()
        google()
    }
}
rootProject.name = "ARCH-ICOM-macOS"
include(":desktop")
