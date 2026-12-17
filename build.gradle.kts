// Plugins are declared here (apply false) so every module's convention plugins find them on one classpath.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.roborazzi) apply false
    alias(libs.plugins.spotless)
    alias(libs.plugins.detekt)
}

val ktlintVersion = libs.versions.ktlint.get()

spotless {
    kotlin {
        target("**/*.kt")
        targetExclude("**/build/**")
        ktlint(ktlintVersion)
    }
    kotlinGradle {
        target("**/*.kts")
        targetExclude("**/build/**")
        ktlint(ktlintVersion)
    }
    format("markdown") {
        target("*.md", "docs/progress/*.md", "docs/prompts/*.md")
        targetExclude("**/build/**")
        trimTrailingWhitespace()
        endWithNewline()
    }
    format("xml") {
        target("**/src/**/*.xml")
        targetExclude("**/build/**")
        trimTrailingWhitespace()
        endWithNewline()
    }
}

detekt {
    buildUponDefaultConfig = true
    config.setFrom(files("config/detekt/detekt.yml"))
    parallel = true
    source.setFrom(
        files(
            subprojects.map { "${it.projectDir}/src" } + "build-logic/convention/src",
        ),
    )
}

// One task for everything CI checks, so .github/workflows/android.yml never changes when modules are added
// (docs/design/11-ci-cd.md §2).
val ciCheck =
    tasks.register("ciCheck") {
        group = "verification"
        description = "Everything CI runs: format, static analysis, lint, unit tests, screenshot tests, string check."
        dependsOn("spotlessCheck", "detekt", "designTokenCheck")
    }

// Feature modules use design tokens only (docs/design/03-design-system.md): no raw colours, font weights or
// sizes. Allowed: 0, 1 and 2 dp. Add `// token-exception: reason` to a line that really needs a literal.
// feature/devtools (the debug gallery) is exempt.
val designTokenCheck =
    tasks.register("designTokenCheck") {
        group = "verification"
        description = "Fails when a feature module hard-codes colours, font weights or sizes."
        val sources =
            fileTree("feature") {
                include("*/src/main/**/*.kt")
                exclude("devtools/**")
            }
        inputs.files(sources)
        val root = rootDir
        doLast {
            val rules =
                listOf(
                    Regex("""Color\(\s*0x""") to "raw colour: use FloveTheme.colors",
                    Regex("""FontWeight\(""") to "FontWeight literal: use FloveTheme.type",
                    Regex(
                        """\b(?!(?:0|1|2)(?:\.0+)?\.dp\b)\d+(?:\.\d+)?\.(?:dp|sp)\b""",
                    ) to "size literal: use a token",
                )
            val problems =
                sources.files.sorted().flatMap { file ->
                    file.readLines().withIndex().flatMap { (index, line) ->
                        val code = line.trim()
                        if (code.startsWith("//") || code.startsWith("*") || "token-exception:" in line) {
                            emptyList()
                        } else {
                            rules.filter { (regex, _) -> regex.containsMatchIn(line) }.map { (_, why) ->
                                "${file.relativeTo(root)}:${index + 1}: $why"
                            }
                        }
                    }
                }
            if (problems.isNotEmpty()) {
                throw GradleException("Design token violations:\n" + problems.joinToString("\n"))
            }
        }
    }

subprojects {
    val module = this
    plugins.withId("com.android.application") {
        ciCheck.configure { dependsOn("${module.path}:lintRelease", "${module.path}:partnerBVariantCheck") }
    }
    // Screenshot modules: verifyRoborazziDebug runs their unit tests too, so it replaces testDebugUnitTest.
    plugins.withId("io.github.takahirom.roborazzi") {
        ciCheck.configure { dependsOn("${module.path}:verifyRoborazziDebug") }
    }
    plugins.withId("com.android.library") {
        // H6: every module is linted, not only :app (checkDependencies stays off, so each module checks its own code).
        ciCheck.configure { dependsOn("${module.path}:lintDebug") }
        if (!module.plugins.hasPlugin("io.github.takahirom.roborazzi")) {
            ciCheck.configure { dependsOn("${module.path}:testDebugUnitTest") }
        }
    }
    plugins.withId("org.jetbrains.kotlin.jvm") {
        ciCheck.configure { dependsOn("${module.path}:test") }
    }
}

// Alias that runs only the English/German resource comparison (it is a unit test in :core:testing).
tasks.register("stringResourcesCheck") {
    group = "verification"
    description = "Compares values/ and values-de/ of every module."
    dependsOn(":core:testing:testDebugUnitTest")
}
