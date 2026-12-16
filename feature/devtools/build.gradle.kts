plugins {
    id("flove.android.library")
    id("flove.android.compose")
    id("flove.screenshot")
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:designsystem"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
}
