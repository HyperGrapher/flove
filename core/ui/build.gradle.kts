plugins {
    id("flove.android.library")
    id("flove.android.compose")
}

dependencies {
    implementation(project(":core:designsystem"))
    implementation(project(":core:model"))
    implementation(libs.androidx.compose.material3)
}
