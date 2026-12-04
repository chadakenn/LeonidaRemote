pluginManagement {
    repositories {
        google()
        mavenCentral {
            // Shared GitHub runner addresses can be rate-limited by Central.
            if (System.getenv("GITHUB_ACTIONS") == "true")
                url = uri("https://maven-central.storage-download.googleapis.com/maven2/")
        }
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral {
            if (System.getenv("GITHUB_ACTIONS") == "true")
                url = uri("https://maven-central.storage-download.googleapis.com/maven2/")
        }
    }
}

rootProject.name = "LeonidaRemote"
include(":protocol")
include(":app")
