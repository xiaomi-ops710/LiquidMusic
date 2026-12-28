pluginManagement {
    resolutionStrategy.eachPlugin {
        if (requested.id.id in listOf("com.android.application", "com.android.library") && requested.version != null) {
            useModule("com.android.tools.build:gradle:${requested.version}")
        }
    }
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven {
            name = "JitPack"
            url = uri("https://jitpack.io")
            content {
                includeGroupByRegex("com\\.github\\.[tT]eam[nN]ew[pP]ipe.*")
            }
        }
    }
}

apply(from = "vendor/liquiddroid/liquiddroid.settings.gradle")

rootProject.name = "LiquidMusic"
include(":app")
