plugins {
    id("flove.android.library")
    id("flove.android.compose")
    id("flove.screenshot")
}

dependencies {
    implementation(project(":core:model"))
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.palette)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
}
