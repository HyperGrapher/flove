plugins {
    id("flove.android.library")
    id("flove.android.compose")
    id("flove.screenshot")
    alias(libs.plugins.kotlin.serialization)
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
}
