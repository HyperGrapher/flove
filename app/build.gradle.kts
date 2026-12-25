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

// Spotify as the player (M21B). The client id is no secret; the client secret stays on the server.
val spotifyClientId = buildValue("FLOVE_SPOTIFY_CLIENT_ID", "SPOTIFY_CLIENT_ID")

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
        // Set for the APK builds only: a number that changes on every run would make CI compile, test and lint :app
        // again although nothing changed (D-341).
        versionCode = System.getenv("APP_VERSION_CODE")?.toIntOrNull() ?: 1
        versionName = System.getenv("APP_VERSION_NAME")?.takeIf { it.isNotBlank() } ?: "0.0-local"

        buildConfigField("String", "SUPABASE_URL", "\"$supabaseUrl\"")
        buildConfigField("String", "SUPABASE_PUBLISHABLE_KEY", "\"$supabasePublishableKey\"")
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"$googleWebClientId\"")
        buildConfigField("boolean", "GOOGLE_SIGN_IN_ENABLED", "true")
        buildConfigField("String", "FCM_APP_ID", "\"${mainFirebase[0]}\"")
        buildConfigField("String", "FCM_API_KEY", "\"${mainFirebase[1]}\"")
        buildConfigField("String", "FCM_PROJECT_ID", "\"${mainFirebase[2]}\"")
        buildConfigField("String", "FCM_SENDER_ID", "\"${mainFirebase[3]}\"")
        buildConfigField("String", "SPOTIFY_CLIENT_ID", "\"$spotifyClientId\"")
        buildConfigField("String", "SPOTIFY_REDIRECT", "\"flove-spotify://callback\"")
        manifestPlaceholders["spotifyScheme"] = "flove-spotify"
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
            // R8 takes most of the time of an APK build, so CI leaves it out of the previews of a pull request; the
            // builds of master have it, like the store build (D-342).
            isMinifyEnabled = System.getenv("FLOVE_SHRINK") != "false"
            isShrinkResources = isMinifyEnabled
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // The map brings native code for four kinds of processor. Phones are ARM; x86 is only for emulators, which
            // use the debug build (D-324).
            ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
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
            buildConfigField("String", "SPOTIFY_REDIRECT", "\"flove-b-spotify://callback\"")
            manifestPlaceholders["spotifyScheme"] = "flove-b-spotify"
            manifestPlaceholders["galleryLabel"] = "Flove B Gallery"
        }
    }

    androidResources {
        // Only the languages we ship; keeps library translations we do not support out of the APK.
        localeFilters += listOf("en", "de")
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
        // The dev APK is downloaded by hand, so the map's native code is compressed in it (D-324).
        jniLibs.useLegacyPackaging = true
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
    implementation(project(":feature:music"))
    implementation(project(":feature:songgames"))
    implementation(project(":feature:calendar"))
    implementation(project(":feature:us"))
    implementation(project(":core:location"))
    implementation(project(":core:spotify"))
    implementation(project(":feature:location"))
    implementation(project(":feature:settings"))
    implementation(project(":widget"))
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

    testImplementation(project(":core:map"))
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
        // the adaptive icon is shared, so its background is what tells the two apart on the launcher
        if (!resDir.file("drawable/ic_launcher_background.xml").asFile.exists()) {
            problems += "missing drawable/ic_launcher_background.xml for Flove B"
        }
        // under themed icons only the monochrome layer is seen (review M19 L3)
        if (!resDir.file("drawable/ic_launcher_monochrome.xml").asFile.exists()) {
            problems += "missing drawable/ic_launcher_monochrome.xml for Flove B"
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

// Open-source licences (D-259): the list in the app is a committed file. `updateLicences` writes it from the POMs of
// the libraries in the release build; `licencesCheck` (part of ciCheck) fails when a library's group is missing in it.
val licenceFile = rootProject.layout.projectDirectory.file("feature/settings/src/main/res/raw/licences.json")

/** Name, whole text (res/raw) or page, and the groups of a licence, by what the POMs call it. */
class LicenceKind(
    val name: String,
    val text: String,
    val url: String,
    val matches: (group: String, pomName: String) -> Boolean,
)
val licenceKinds =
    listOf(
        LicenceKind("Apache License 2.0", "licence_apache_2", "") { group, name ->
            "Apache" in name || group == "com.google.guava"
        },
        LicenceKind("MIT License (Supabase Kotlin)", "licence_supabase", "") { group, _ ->
            group == "io.github.jan-tennert.supabase"
        },
        LicenceKind("MIT License (SLF4J)", "licence_slf4j", "") { group, _ -> group == "org.slf4j" },
        LicenceKind(
            "BSD 2-Clause (MapLibre)",
            "",
            "https://github.com/maplibre/maplibre-native/blob/main/LICENSE.md",
        ) { group, _ -> group.startsWith("org.maplibre") },
        LicenceKind(
            "BSD 3-Clause (Protocol Buffers, as bundled by Jetpack DataStore)",
            "licence_protobuf",
            "",
        ) { _, name ->
            name ==
                "BSD-3-Clause"
        },
        LicenceKind("Android SDK terms", "", "https://developer.android.com/studio/terms.html") { _, name ->
            name == "Android Software Development Kit License"
        },
    )

fun modulesOf(root: ResolvedComponentResult): List<ModuleComponentIdentifier> {
    val seen = mutableSetOf<ComponentIdentifier>()
    val open = ArrayDeque(listOf(root))
    while (open.isNotEmpty()) {
        val next = open.removeFirst()
        if (!seen.add(next.id)) continue
        next.dependencies.filterIsInstance<ResolvedDependencyResult>().forEach { open += it.selected }
    }
    return seen.filterIsInstance<ModuleComponentIdentifier>()
}

tasks.register("updateLicences") {
    group = "build setup"
    description = "Writes the list of open-source licences from the libraries in the release build."
    notCompatibleWithConfigurationCache("asks Maven for the POMs")
    doLast {
        val licence = Regex("<license>.*?<name>(.*?)</name>", RegexOption.DOT_MATCHES_ALL)
        val root =
            configurations
                .getByName("releaseRuntimeClasspath")
                .incoming.resolutionResult.root
        val components =
            dependencies
                .createArtifactResolutionQuery()
                .forComponents(modulesOf(root))
                .withArtifacts(MavenModule::class.java, MavenPomArtifact::class.java)
                .execute()
                .resolvedComponents
        val groups =
            components.groupBy({ component ->
                val id = component.id as ModuleComponentIdentifier
                val pom =
                    component
                        .getArtifacts(
                            MavenPomArtifact::class.java,
                        ).filterIsInstance<ResolvedArtifactResult>()
                val text =
                    pom
                        .firstOrNull()
                        ?.file
                        ?.readText()
                        .orEmpty()
                val name =
                    licence
                        .find(text)
                        ?.groupValues
                        ?.get(1)
                        ?.trim()
                        .orEmpty()
                licenceKinds.firstOrNull { it.matches(id.group, name) }
                    ?: error("No known licence for $id (\"$name\"): add it to licenceKinds")
            }) { (it.id as ModuleComponentIdentifier).group }
        val listed =
            licenceKinds.mapNotNull { kind ->
                groups[kind]?.let {
                    mapOf(
                        "name" to kind.name,
                        "text" to kind.text,
                        "url" to kind.url,
                        "libraries" to it.distinct().sorted(),
                    )
                }
            }
        val drawn =
            listOf(
                // no POM: the kit is a file of Spotify's GitHub releases (D-350)
                mapOf(
                    "name" to "Apache License 2.0 (Spotify App Remote)",
                    "text" to "licence_spotify",
                    "url" to "",
                    "libraries" to listOf("com.spotify.android"),
                ),
                mapOf(
                    "name" to "ISC License",
                    "text" to "licence_lucide",
                    "url" to "",
                    "libraries" to listOf("Lucide icons"),
                ),
                mapOf(
                    "name" to "SIL Open Font License 1.1",
                    "text" to "licence_plus_jakarta_sans",
                    "url" to "",
                    "libraries" to listOf("Plus Jakarta Sans"),
                ),
                mapOf(
                    "name" to "Open Database License (map data)",
                    "text" to "",
                    "url" to "https://www.openstreetmap.org/copyright",
                    "libraries" to listOf("OpenStreetMap contributors", "OpenMapTiles", "OpenFreeMap"),
                ),
            )
        val json = groovy.json.JsonOutput.toJson(mapOf("groups" to listed + drawn))
        licenceFile.asFile.writeText(groovy.json.JsonOutput.prettyPrint(json) + "\n")
    }
}

tasks.register("licencesCheck") {
    group = "verification"
    description = "Fails when a library of the release build is missing in the app's list of licences."
    val shipped =
        configurations.named { it == "releaseRuntimeClasspath" }.let { found ->
            provider { found.single() }.flatMap { it.incoming.resolutionResult.rootComponent }.map { root ->
                modulesOf(root).map { it.group }.distinct().sorted()
            }
        }
    val file = licenceFile.asFile
    inputs.file(file)
    inputs.property("shipped", shipped)
    doLast {
        val text = file.readText()
        val missing = shipped.get().filter { "\"$it\"" !in text }
        check(missing.isEmpty()) { "Missing in licences.json: $missing. Run ./gradlew :app:updateLicences" }
    }
}
