plugins {
    id("flove.android.library")
    id("flove.android.compose")
}

dependencies {
    implementation(project(":core:designsystem"))
    implementation(libs.androidx.compose.material3)
}
