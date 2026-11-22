pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // PICO Spatial SDK artifacts are published here.
        maven {
            url = uri("https://artifact.bytedance.com/repository/Volcengine")
            name = "Volcengine"
            content { includeGroupByRegex("com\\.pico.*") }
        }
    }
}

rootProject.name = "dp"

include(":app")
