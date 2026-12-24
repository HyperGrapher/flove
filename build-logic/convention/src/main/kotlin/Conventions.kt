import com.android.build.api.dsl.CommonExtension
import org.gradle.api.JavaVersion
import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalog
import org.gradle.api.artifacts.VersionCatalogsExtension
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
        // An API newer than minSdk 26 without a guard crashes on the S7 (review H6).
        error += "NewApi"
        // Lint complains about newer dependency versions; version bumps are our own call.
        disable += setOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion")
    }
    configureKotlinJvmTarget()
    configureTests()
}

/** Short-lived test JVMs: the quick compiler and the small collector. */
internal fun Project.configureTests() {
    tasks.withType<org.gradle.api.tasks.testing.Test>().configureEach {
        val how = System.getenv("FLOVE_TEST_JVM").orEmpty()
        if ("c1" in how) jvmArgs("-XX:TieredStopAtLevel=1", "-XX:+UseSerialGC", "-Xshare:auto")
        if ("fork" in how) maxParallelForks = 4
    }
}

internal fun Project.configureKotlinJvmTarget() {
    tasks.withType<KotlinCompile>().configureEach {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
            allWarningsAsErrors.set(false)
        }
    }
}
