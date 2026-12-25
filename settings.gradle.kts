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
        // Spotify's App Remote is only published as a file of its GitHub releases (D-350). Nothing else may come from
        // there, and gradle/verification-metadata.xml holds the checksum the file must have.
        exclusiveContent {
            forRepository {
                ivy("https://github.com/spotify/android-sdk/releases/download") {
                    patternLayout {
                        artifact("v[revision]-appremote_v2.1.0-auth/spotify-app-remote-release-[revision].[ext]")
                    }
                    metadataSources { artifact() }
                }
            }
            filter { includeModule("com.spotify.android", "app-remote") }
        }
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
include(":core:spotify")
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
include(":feature:songgames")
include(":feature:letters")
include(":feature:calendar")
include(":feature:us")
include(":feature:location")
include(":feature:settings")
include(":feature:devtools")
include(":feature:premium")
include(":widget")
