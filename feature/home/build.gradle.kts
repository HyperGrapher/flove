plugins {
    id("flove.android.feature")
    id("flove.screenshot")
}

dependencies {
    implementation(project(":core:data"))
    implementation(project(":core:notifications"))
    implementation(project(":feature:rituals"))
    implementation(libs.androidx.compose.material3)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
}
