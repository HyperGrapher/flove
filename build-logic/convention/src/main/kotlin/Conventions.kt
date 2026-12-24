import com.android.build.api.dsl.CommonExtension
import org.gradle.api.JavaVersion
import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalog
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.api.tasks.testing.Test
import org.gradle.kotlin.dsl.getByType
import org.gradle.kotlin.dsl.withType
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

internal val Project.libs: VersionCatalog
    get() = extensions.getByType<VersionCatalogsExtension>().named("libs")

internal fun VersionCatalog.lib(alias: String) = findLibrary(alias).get()

internal fun VersionCatalog.plugin(alias: String) = findPlugin(alias).get().get().pluginId

internal const val COMPILE_SDK = 37
internal const val COMPILE_SDK_MINOR = 1
internal const val MIN_SDK = 26
internal const val TARGET_SDK = 36

/** `:core:designsystem` becomes `com.hypergrapher.flove.core.designsystem`. */
internal fun Project.floveNamespace(): String =
    "com.hypergrapher.flove." + path.removePrefix(":").replace(':', '.').replace('-', '_')

/** SDK levels, Java 17 bytecode and lint rules shared by every Android module. */
internal fun Project.configureAndroidCommon(android: CommonExtension) {
    android.compileSdk {
        version = release(COMPILE_SDK) { minorApiLevel = COMPILE_SDK_MINOR }
    }
    android.defaultConfig.minSdk = MIN_SDK
    android.compileOptions.sourceCompatibility = JavaVersion.VERSION_17
    android.compileOptions.targetCompatibility = JavaVersion.VERSION_17
    android.lint.apply {
        abortOnError = true
        checkDependencies = false
        // A forgotten German string is a build error (docs/design/08-i18n.md).
        error += "MissingTranslation"
        // Lint reads the app's code; test sources are for detekt and the compiler. Two fewer analyses per module (D-341).
        ignoreTestSources = true
        // The lint job checks every module, fatal errors included, so the APK build does not repeat it (D-341).
        checkReleaseBuilds = false
        // An API newer than minSdk 26 without a guard crashes on the S7 (review H6).
        error += "NewApi"
        // Lint complains about newer dependency versions; version bumps are our own call.
        disable += setOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion")
    }
    configureKotlinJvmTarget()
    configureTests()
}

/**
 * How test JVMs run (D-341).
 *
 * They live for seconds, so the JVM's quick compiler and its simplest collector are enough: with the optimising
 * compiler the same tests took twice the processor time, most of it spent compiling.
 *
 * Modules with many screenshots run their test classes in up to four JVMs at once. Small modules stay with one:
 * starting a JVM with Robolectric costs about as much as twenty screenshots.
 */
internal fun Project.configureTests() {
    val shots = projectDir.resolve("screenshots").list()?.size ?: 0
    tasks.withType<Test>().configureEach {
        jvmArgs("-XX:TieredStopAtLevel=1", "-XX:+UseSerialGC")
        maxParallelForks = (1 + shots / SHOTS_PER_FORK).coerceAtMost(Runtime.getRuntime().availableProcessors())
    }
}

private const val SHOTS_PER_FORK = 30

internal fun Project.configureKotlinJvmTarget() {
    tasks.withType<KotlinCompile>().configureEach {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
            allWarningsAsErrors.set(false)
        }
    }
}
