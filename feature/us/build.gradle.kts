plugins {
    id("flove.android.feature")
    id("flove.screenshot")
}

dependencies {
    implementation(project(":core:data"))
    implementation(project(":feature:music"))
    implementation(project(":feature:rituals"))
    implementation(libs.androidx.compose.material3)
    testImplementation(project(":core:testing"))
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
}
