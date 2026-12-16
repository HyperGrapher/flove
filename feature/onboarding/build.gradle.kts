plugins {
    id("flove.android.feature")
    id("flove.screenshot")
}

dependencies {
    implementation(project(":core:data"))
    implementation(project(":feature:pairing"))
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.activity.compose)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
}
