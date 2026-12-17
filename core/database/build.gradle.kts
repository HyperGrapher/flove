plugins {
    id("flove.android.library")
    id("flove.hilt")
}

ksp {
    // Room schemas are committed (core/database/schemas) so migrations can be tested; no destructive fallback.
    arg("room.schemaLocation", "$projectDir/schemas")
}

android {
    testOptions.unitTests.isIncludeAndroidResources = true
    sourceSets
        .getByName("test")
        .assets.directories
        .add("$projectDir/schemas")
}

dependencies {
    api(project(":core:model"))
    api(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    "ksp"(libs.androidx.room.compiler)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.androidx.room.testing)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.kotlinx.coroutines.test)
}
