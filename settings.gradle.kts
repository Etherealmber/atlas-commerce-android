pluginManagement {
    repositories {
        google()
        gradlePluginPortal()
        // A read-only Central mirror avoids Central 429s; keep Maven Central as the fallback.
        maven {
            name = "GoogleMavenCentralMirror"
            url = uri("https://maven-central.storage-download.googleapis.com/maven2/")
        }
        mavenCentral()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        // A read-only Central mirror avoids Central 429s; keep Maven Central as the fallback.
        maven {
            name = "GoogleMavenCentralMirror"
            url = uri("https://maven-central.storage-download.googleapis.com/maven2/")
        }
        mavenCentral()
    }
}
rootProject.name = "AtlasCommerce"
include(":app")
