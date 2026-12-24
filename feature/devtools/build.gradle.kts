plugins {
    id("flove.android.feature")
    id("flove.screenshot")
}

// The app sets the gallery launcher label per build (Flove / Flove B); this default is for the module's own tests.
android {
    defaultConfig {
        manifestPlaceholders["galleryLabel"] = "Flove Gallery"
    }
}

dependencies {
    implementation(project(":core:data"))
    implementation(project(":core:map"))
    implementation(project(":core:notifications"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
}
