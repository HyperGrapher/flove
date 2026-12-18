plugins {
    id("flove.android.feature")
}

dependencies {
    implementation(project(":core:data"))
    implementation(libs.androidx.compose.material3)
    testImplementation(project(":core:testing"))
}
