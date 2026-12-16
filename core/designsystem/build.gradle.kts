plugins {
    id("flove.android.library")
    id("flove.android.compose")
    id("flove.screenshot")
}

dependencies {
    implementation(project(":core:model"))
    implementation(libs.androidx.compose.material3)
}
