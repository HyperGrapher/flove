plugins {
    id("flove.android.feature")
    id("flove.screenshot")
}

dependencies {
    implementation(project(":core:data"))
    implementation(project(":feature:calendar"))
    implementation(project(":feature:memories"))
    implementation(project(":feature:music"))
    implementation(project(":core:notifications"))
    implementation(project(":feature:rituals"))
    implementation(libs.androidx.compose.material3)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
}
