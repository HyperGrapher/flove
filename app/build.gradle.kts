import groovy.json.JsonSlurper
import java.util.Properties

plugins {
    id("flove.android.application")
    id("flove.hilt")
    id("flove.screenshot")
    alias(libs.plugins.kotlin.serialization)
}

// Build-time values: environment variable first (CI), then local.properties (sandbox), else empty.
// Missing values must never break the build; the features that need them show "not configured".
val localProperties =
    Properties().apply {
        val file = rootProject.file("local.properties")
        if (file.exists()) file.inputStream().use { load(it) }
    }

fun buildValue(
    envName: String,
    propertyName: String = envName,
): String =
    System.getenv(envName)?.takeIf { it.isNotBlank() }
        ?: localProperties.getProperty(propertyName)?.takeIf { it.isNotBlank() }
        ?: ""

val supabaseUrl = buildValue("FLOVE_SUPABASE_URL", "SUPABASE_URL")
val supabasePublishableKey = buildValue("FLOVE_SUPABASE_PUBLISHABLE_KEY", "SUPABASE_PUBLISHABLE_KEY")
val googleWebClientId = buildValue("FLOVE_GOOGLE_WEB_CLIENT_ID", "GOOGLE_WEB_CLIENT_ID")
val mapsApiKey = buildValue("FLOVE_MAPS_API_KEY", "MAPS_API_KEY")

// Flove B (docs/plan/M04a-solo-testing.md): Google sign-in needs its own Android OAuth client for the .b package,
// so it stays off in that build until the repository variable FLOVE_B_GOOGLE is "true".
val partnerBGoogleSignIn = System.getenv("FLOVE_B_GOOGLE") == "true"
val devTools = System.getenv("FLOVE_DEV_TOOLS") == "true"

val keystoreFile: String? = System.getenv("ANDROID_KEYSTORE_FILE")?.takeIf { it.isNotBlank() }

// Push (docs/design/09-notifications.md): the Firebase values come from app/google-services.json, which is not in the
// repository (CI writes it from a secret). A missing file or a missing client entry leaves the values empty: push is
// "not configured" for that build, and the build still succeeds.
val googleServices: Map<*, *>? =
    file("google-services.json").takeIf { it.exists() }?.let { JsonSlurper().parse(it) as? Map<*, *> }

/** appId, apiKey, projectId, senderId for the Android client of [packageName], or four empty strings. */
fun firebaseFields(packageName: String): List<String> {
    val json = googleServices ?: return List(4) { "" }
    val project = json["project_info"] as? Map<*, *>
    val client =
        (json["client"] as? List<*>)?.filterIsInstance<Map<*, *>>()?.firstOrNull { entry ->
            ((entry["client_info"] as? Map<*, *>)?.get("android_client_info") as? Map<*, *>)?.get("package_name") ==
                packageName
        }
    val info = client?.get("client_info") as? Map<*, *>
    val apiKey = ((client?.get("api_key") as? List<*>)?.firstOrNull() as? Map<*, *>)?.get("current_key") as? String
    return listOf(
        info?.get("mobilesdk_app_id") as? String ?: "",
        apiKey.orEmpty(),
        project?.get("project_id") as? String ?: "",
        project?.get("project_number") as? String ?: "",
    )
}

val mainFirebase = firebaseFields("com.hypergrapher.flove")
val partnerBFirebase = firebaseFields("com.hypergrapher.flove.b")

android {
    defaultConfig {
        applicationId = "com.hypergrapher.flove"
        versionCode = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionName = System.getenv("APP_VERSION_NAME")?.takeIf { it.isNotBlank() } ?: "0.0-local"

        buildConfigField("String", "SUPABASE_URL", "\"$supabaseUrl\"")
        buildConfigField("String", "SUPABASE_PUBLISHABLE_KEY", "\"$supabasePublishableKey\"")
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"$googleWebClientId\"")
        buildConfigField("boolean", "GOOGLE_SIGN_IN_ENABLED", "true")
        buildConfigField("String", "FCM_APP_ID", "\"${mainFirebase[0]}\"")
        buildConfigField("String", "FCM_API_KEY", "\"${mainFirebase[1]}\"")
        buildConfigField("String", "FCM_PROJECT_ID", "\"${mainFirebase[2]}\"")
        buildConfigField("String", "FCM_SENDER_ID", "\"${mainFirebase[3]}\"")
        manifestPlaceholders["MAPS_API_KEY"] = mapsApiKey
        manifestPlaceholders["galleryLabel"] = "Flove Gallery"
    }

    buildFeatures {
        buildConfig = true
    }

    signingConfigs {
        if (keystoreFile != null) {
            create("release") {
                storeFile = file(keystoreFile)
                storePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("ANDROID_KEY_ALIAS")
                keyPassword = System.getenv("ANDROID_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Without the signing secrets (local builds, fork PRs) fall back to the debug key so the
            // release build still assembles and installs.
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }

        // Flove B: the same code and backend as the dev app, installable next to it as partner B.
        // Own id, label and icon (src/partnerB/res), so it keeps its own session and data.
        create("partnerB") {
            initWith(getByName("release"))
            applicationIdSuffix = ".b"
            matchingFallbacks += listOf("release")
            buildConfigField("boolean", "GOOGLE_SIGN_IN_ENABLED", partnerBGoogleSignIn.toString())
            buildConfigField("String", "FCM_APP_ID", "\"${partnerBFirebase[0]}\"")
            buildConfigField("String", "FCM_API_KEY", "\"${partnerBFirebase[1]}\"")
            buildConfigField("String", "FCM_PROJECT_ID", "\"${partnerBFirebase[2]}\"")
            buildConfigField("String", "FCM_SENDER_ID", "\"${partnerBFirebase[3]}\"")
            manifestPlaceholders["galleryLabel"] = "Flove B Gallery"
        }
    }

    androidResources {
        // Only the languages we ship; keeps library translations we do not support out of the APK.
        localeFilters += listOf("en", "de")
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:model"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:ui"))
    implementation(project(":core:data"))
    implementation(project(":core:network"))
    implementation(project(":core:notifications"))
    implementation(project(":feature:auth"))
    implementation(project(":feature:onboarding"))
    implementation(project(":feature:pairing"))
    implementation(project(":feature:home"))
    implementation(project(":core:premium"))
    implementation(project(":feature:questions"))
    implementation(project(":feature:rituals"))
    implementation(project(":feature:premium"))
    implementation(project(":feature:explore"))
    implementation(project(":feature:extras"))
    implementation(project(":feature:games"))
    implementation(project(":feature:feed"))
    implementation(project(":feature:memories"))
    implementation(project(":feature:letters"))
    implementation(project(":feature:calendar"))
    implementation(project(":feature:us"))
    // Debug builds get a second launcher icon with the component gallery. CI dev APKs are release builds,
    // so they get it too when FLOVE_DEV_TOOLS=true (set in android.yml until the Play build in M22).
    debugImplementation(project(":feature:devtools"))
    if (devTools) {
        releaseImplementation(project(":feature:devtools"))
        add("partnerBImplementation", project(":feature:devtools"))
    }

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.hilt.navigation.compose)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.serialization.json)
}

// Flove B must stay installable next to Flove: checked in ciCheck (docs/plan/M04a-solo-testing.md).
tasks.register("partnerBVariantCheck") {
    group = "verification"
    description = "Checks the Flove B build type: own id, label and icons, no fixed provider authority."
    val suffix = android.buildTypes.getByName("partnerB").applicationIdSuffix
    val resDir = layout.projectDirectory.dir("src/partnerB/res")
    val manifest = layout.projectDirectory.file("src/main/AndroidManifest.xml")
    inputs.files(resDir.asFileTree, manifest)
    doLast {
        val problems = mutableListOf<String>()
        if (suffix != ".b") problems += "applicationIdSuffix must be .b, is $suffix"
        val label = resDir.file("values/strings.xml").asFile
        if (!label.exists() ||
            !label.readText().contains(">Flove B<")
        ) {
            problems += "app_name must be Flove B in src/partnerB/res"
        }
        for (dpi in listOf("mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi")) {
            for (name in listOf("ic_launcher.png", "ic_launcher_round.png")) {
                if (!resDir.file("mipmap-$dpi/$name").asFile.exists()) {
                    problems +=
                        "missing mipmap-$dpi/$name for Flove B"
                }
            }
        }
        // A literal authority would clash when both apps are installed.
        if (Regex("""android:authorities="(?!\$\{applicationId\})""").containsMatchIn(manifest.asFile.readText())) {
            problems += "provider authorities must use \${'$'}{applicationId}"
        }
        if (problems.isNotEmpty()) {
            throw GradleException("Flove B variant problems:\n" + problems.joinToString("\n") { "  $it" })
        }
    }
}
