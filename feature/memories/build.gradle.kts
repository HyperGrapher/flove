plugins {
    id("flove.android.feature")
    id("flove.screenshot")
}

dependencies {
    testImplementation(libs.coil.compose)
    implementation(project(":core:data"))
    implementation(libs.androidx.compose.material3)
    testImplementation(project(":core:testing"))
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
}
