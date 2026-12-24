plugins {
    id("flove.jvm.library")
    alias(libs.plugins.kotlin.serialization)
}

dependencies {
    api(libs.androidx.navigation3.runtime)
    api(libs.kotlinx.serialization.json)
}

// the example links that the server's tests read too
sourceSets.test {
    resources.srcDir(rootProject.file("supabase/functions/_shared/testdata"))
}
