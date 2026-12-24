plugins {
    id("flove.android.feature")
    id("flove.screenshot")
}

dependencies {
    testImplementation(libs.coil.compose)
    implementation(project(":core:data"))
    implementation(project(":core:location"))
    implementation(project(":core:map"))
    implementation(project(":core:premium"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    testImplementation(project(":core:testing"))
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
}
