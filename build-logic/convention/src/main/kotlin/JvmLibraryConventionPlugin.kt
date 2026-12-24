import org.gradle.api.JavaVersion
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.api.tasks.compile.JavaCompile
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies
import org.gradle.kotlin.dsl.named
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

/** Pure Kotlin/JVM modules (`core:model`, `core:common`): fast tests, no Android. */
class JvmLibraryConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) =
        with(target) {
            pluginManager.apply("org.jetbrains.kotlin.jvm")
            extensions.configure<JavaPluginExtension> {
                sourceCompatibility = JavaVersion.VERSION_17
                targetCompatibility = JavaVersion.VERSION_17
            }
            configureKotlinJvmTarget()
            configureTests()
            limitToJava8Api()
            dependencies {
                add("testImplementation", libs.lib("junit"))
                add("testImplementation", libs.lib("kotlinx-coroutines-test"))
            }
        }
}

/**
 * Android lint (NewApi) never sees these modules, so their main code compiles against the Java 8 API: what Android 8.0
 * (minSdk 26, the S7) has. A newer JDK call, like `LocalDate.EPOCH` (Java 9), is a compile error here instead of a
 * crash on the phone (D-252). Tests keep the full JDK.
 */
private fun Project.limitToJava8Api() {
    tasks.named<KotlinCompile>("compileKotlin") {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_1_8)
            freeCompilerArgs.add("-Xjdk-release=1.8")
        }
    }
    tasks.named<JavaCompile>("compileJava") {
        options.release.set(JAVA_8)
    }
}

private const val JAVA_8 = 8
