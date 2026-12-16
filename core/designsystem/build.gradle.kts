plugins {
    id("flove.android.library")
    id("flove.android.compose")
}

dependencies {
    implementation(libs.androidx.compose.material3)
    // M00 only: tab icons approximate the Lucide set. M01 replaces them with Lucide vectors and drops this.
    implementation(libs.androidx.compose.material.icons.extended)
}
