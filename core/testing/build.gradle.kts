plugins {
    id("flove.android.library")
    id("flove.android.compose")
    id("flove.screenshot")
}

val stringResources =
    fileTree(rootDir) {
        include("**/src/main/res/values*/strings.xml")
        exclude("**/build/**")
    }

tasks.withType<Test>().configureEach {
    // The string check reads every module's strings.xml (docs/design/08-i18n.md §5).
    systemProperty("flove.rootDir", rootDir.absolutePath)
    inputs.files(stringResources).withPropertyName("stringResources")
}

dependencies {
    api(project(":core:common"))
    api(project(":core:model"))
    api(project(":core:network"))
    api(project(":core:database"))
    api(project(":core:datastore"))
    api(project(":core:data"))
    api(project(":core:location"))
    implementation(project(":core:designsystem"))
    implementation(libs.androidx.compose.ui.test.junit4)
    implementation(libs.robolectric)
    implementation(libs.roborazzi)
    implementation(libs.roborazzi.compose)
    implementation(libs.androidx.core.ktx)
    // the repositories take their listeners as dagger.Lazy
    implementation(libs.hilt.android)
    implementation(libs.junit)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.test)
}
