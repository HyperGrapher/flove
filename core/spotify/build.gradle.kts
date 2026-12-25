plugins {
    id("flove.android.library")
    id("flove.hilt")
}

android {
    defaultConfig { consumerProguardFiles("consumer-rules.pro") }
}

// The only code that touches Spotify's App Remote kit (docs/design/14-music.md 5.6). Everything else sees SpotifyRemote
// of core:data, so tests and screenshots need no Spotify.
dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:model"))
    implementation(project(":core:data"))
    implementation(variantOf(libs.spotify.app.remote) { artifactType("aar") })
    // the kit reads Spotify's answers with it, and its file names no dependencies
    implementation(libs.gson)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    testImplementation(project(":core:testing"))
}
