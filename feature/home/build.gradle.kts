plugins {
    id("flove.android.feature")
    id("flove.screenshot")
}

dependencies {
    implementation(project(":core:data"))
    implementation(libs.androidx.compose.material3)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
}
