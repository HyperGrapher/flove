pluginManagement {
    includeBuild("build-logic")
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
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "flove"

include(":app")
include(":core:common")
include(":core:model")
include(":core:designsystem")
include(":core:ui")
include(":core:network")
include(":core:database")
include(":core:datastore")
include(":core:data")
include(":core:notifications")
include(":core:premium")
include(":core:location")
include(":core:map")
include(":core:testing")
include(":feature:auth")
include(":feature:onboarding")
include(":feature:pairing")
include(":feature:home")
include(":feature:questions")
include(":feature:explore")
include(":feature:extras")
include(":feature:games")
include(":feature:feed")
include(":feature:rituals")
include(":feature:memories")
include(":feature:music")
include(":feature:letters")
include(":feature:calendar")
include(":feature:us")
include(":feature:location")
include(":feature:settings")
include(":feature:devtools")
include(":feature:premium")
include(":widget")
