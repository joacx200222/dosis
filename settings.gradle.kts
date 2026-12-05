pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "dosis"

include(":shared")
include(":sync")
include(":androidApp")
include(":wearApp")
include(":webApp")
