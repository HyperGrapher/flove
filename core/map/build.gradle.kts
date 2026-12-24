plugins {
    id("flove.android.library")
    id("flove.android.compose")
    id("flove.screenshot")
    alias(libs.plugins.kotlin.serialization)
}

android {
    defaultConfig { testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner" }
}

// The one map of the app (docs/design/06-location.md §6): MapLibre with OpenFreeMap tiles, no key. Location, places and
// memories all use it, so MapLibre's types stay in here.
dependencies {
    api(project(":core:model"))
    implementation(project(":core:designsystem"))
    implementation(libs.maplibre)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.coil.compose)
    implementation(libs.kotlinx.serialization.json)
    testImplementation(project(":core:testing"))

    // The real map on an emulator (.github/workflows/map.yml, D-326).
    androidTestImplementation(libs.androidx.activity.compose)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
