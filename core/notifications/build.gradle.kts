plugins {
    id("flove.android.library")
    id("flove.android.compose")
    id("flove.hilt")
    alias(libs.plugins.kotlin.serialization)
}

// Push notifications (docs/design/09-notifications.md). Firebase Messaging is the only Firebase product; the app
// configures it from the google-services.json values in BuildConfig, so a missing file means "push off", not a failed build.
dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:model"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:data"))
    implementation(project(":core:datastore"))
    implementation(libs.firebase.messaging)
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(project(":core:testing"))
}

android {
    // The text tests read this module's strings through Robolectric (same setting as the screenshot convention).
    testOptions.unitTests.isIncludeAndroidResources = true
}
