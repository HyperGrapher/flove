plugins {
    id("flove.android.library")
    id("flove.android.compose")
    id("flove.hilt")
}

// What the phone does for location (docs/design/06-location.md §3-§5, §7): reading positions, the trip service and the
// geofences. The screens only see the interfaces, so tests and screenshots need no Play services.
dependencies {
    api(project(":core:model"))
    implementation(project(":core:common"))
    implementation(project(":core:data"))
    implementation(project(":core:notifications"))
    implementation(project(":core:designsystem"))
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.play.services.location)
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(project(":core:testing"))
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.work.testing)
}
