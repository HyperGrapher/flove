plugins {
    id("flove.android.feature")
    id("flove.screenshot")
}

dependencies {
    implementation(project(":core:data"))
    implementation(project(":core:notifications"))
    // the Google sign-in that proves who deletes an account
    implementation(project(":feature:auth"))
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.activity.compose)
    implementation(libs.kotlinx.serialization.json)
    testImplementation(project(":core:testing"))
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
}
