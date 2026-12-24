import io.gitlab.arturbosch.detekt.Detekt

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
    source.setFrom(files("build-logic/convention/src"))
}

// One detekt task per module instead of one for the whole repository: an edit checks its own module (about two seconds
// instead of twenty-five), and the build cache keeps the others (D-341). detekt reads each file on its own, so
// the findings are the same.
subprojects {
    val module = this
    val check =
        rootProject.tasks.register<Detekt>("detekt" + module.path.replace(':', '-')) {
            group = "verification"
            description = "detekt for ${module.path}."
            buildUponDefaultConfig = true
            config.setFrom(rootProject.files("config/detekt/detekt.yml"))
            parallel = true
            setSource(module.files("src"))
            include("**/*.kt")
            basePath = rootDir.path
            // Without a report the task has no output, and Gradle would run it every time.
            reports {
                txt.required.set(true)
                txt.outputLocation.set(module.layout.buildDirectory.file("reports/detekt/detekt.txt"))
                listOf(html, xml, sarif, md).forEach { it.required.set(false) }
            }
        }
    rootProject.tasks.named("detekt") { dependsOn(check) }
}

// What CI checks, in two halves that CI runs on separate machines at the same time (docs/design/11-ci-cd.md §2, D-210):
//   ciLint  = formatting, detekt, design tokens, the Flove B variant check and Android lint of every module
//   ciTest  = unit and screenshot tests of every module (the string check included)
//   ciCheck = both: the full gate. The final push of a PR and every master build run it.
// affectedLint / affectedTest / affectedCheck do the same for the modules the branch changed and every module that
// depends on them; CI runs them for PRs with the tests-only label.
//   quickCheck = what Claude Code runs before a push (D-341): formatting, detekt, design tokens, the tests of the
//                changed modules themselves, and the app compiles. CI does the modules that use them.
// CI splits the tests over machines with -Pflove.shard=<i>/<n>: every module's tests run in exactly one shard.
// The task lists are filled once every module is configured, so this file never changes when modules are added.
val globalChecks = listOf("spotlessCheck", "detekt", "designTokenCheck")

val ciLint =
    tasks.register("ciLint") {
        group = "verification"
        description = "Formatting, detekt, design tokens, Flove B variant check and Android lint of every module."
        dependsOn(globalChecks)
    }
val ciTest =
    tasks.register("ciTest") {
        group = "verification"
        description = "Unit and screenshot tests of every module, the string check included."
    }
tasks.register("ciCheck") {
    group = "verification"
    description = "Everything CI runs: format, static analysis, lint, unit tests, screenshot tests, string check."
    dependsOn(ciLint, ciTest)
}

val affectedLint =
    tasks.register("affectedLint") {
        group = "verification"
        description = "Like ciLint, but Android lint only for changed modules and the modules that use them."
        dependsOn(globalChecks)
    }
val affectedTest =
    tasks.register("affectedTest") {
        group = "verification"
        description = "Like ciTest, but only for changed modules and the modules that use them."
    }
tasks.register("affectedCheck") {
    group = "verification"
    description = "affectedLint + affectedTest: the fast check before a step push (D-210)."
    dependsOn(affectedLint, affectedTest)
}

val quickCheck =
    tasks.register("quickCheck") {
        group = "verification"
        description = "Before a push: formatting, detekt, design tokens, tests of changed modules, the app compiles."
        dependsOn(globalChecks)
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

/** What a module costs in a shard before its first test, in screenshots: a test JVM with Robolectric starts. */
val moduleWeight = 10

// Per module: the task that runs its tests and its lint tasks.
val moduleTestTask = mutableMapOf<String, String>()
val moduleLintTasks = mutableMapOf<String, List<String>>()

subprojects {
    val module = this
    plugins.withId("com.android.application") {
        // The debug variant, as for the libraries: the release lint compiled and analysed every module a second time
        // and there is no release-only code to find (D-341).
        moduleLintTasks[module.path] = listOf("lintDebug", "partnerBVariantCheck", "licencesCheck")
        moduleTestTask.putIfAbsent(module.path, "testDebugUnitTest")
    }
    plugins.withId("com.android.library") {
        // H6: every module is linted, not only :app (checkDependencies stays off, so each module checks its own code).
        moduleLintTasks[module.path] = listOf("lintDebug")
        moduleTestTask.putIfAbsent(module.path, "testDebugUnitTest")
    }
    // Screenshot modules: verifyRoborazziDebug runs their unit tests too, so it replaces testDebugUnitTest.
    plugins.withId("io.github.takahirom.roborazzi") {
        moduleTestTask[module.path] = "verifyRoborazziDebug"
    }
    plugins.withId("org.jetbrains.kotlin.jvm") {
        moduleTestTask.putIfAbsent(module.path, "test")
    }
}

/** Lines printed by a git command in the root directory, or null when git fails (no repository, unknown base). */
fun gitLines(vararg args: String): List<String>? {
    val output =
        providers.exec {
            commandLine("git", *args)
            isIgnoreExitValue = true
        }
    if (output.result.get().exitValue != 0) return null
    return output.standardOutput.asText
        .get()
        .lines()
        .map { it.trim() }
        .filter { it.isNotEmpty() }
}

/** What a branch touches: the modules with a changed file, and whether a string file is among the changes. */
class Changes(
    val modules: Set<String>,
    val strings: Boolean,
)

/**
 * Module paths touched by the branch (committed since it left the base, uncommitted and untracked files). Null means
 * "check every module": git could not tell, a build file shared by all modules changed, or -Pflove.affected=all.
 */
fun changedModules(): Changes? {
    if (providers.gradleProperty("flove.affected").orNull == "all") return null
    val base = providers.gradleProperty("flove.affectedBase").getOrElse("origin/master")
    val committed = gitLines("diff", "--name-only", "--no-renames", "$base...HEAD")
    if (committed == null) {
        logger.warn("affected: git could not compare with $base, so every module is checked.")
        return null
    }
    val uncommitted = gitLines("diff", "--name-only", "--no-renames", "HEAD").orEmpty()
    val untracked = gitLines("ls-files", "--others", "--exclude-standard").orEmpty()
    val changed = (committed + uncommitted + untracked).toSortedSet()

    // Files every module is built with: any change there checks everything.
    val sharedDirs = listOf("build-logic/", "gradle/", "config/")
    val sharedFiles = setOf("build.gradle.kts", "settings.gradle.kts", "gradle.properties", "gradlew", "gradlew.bat")
    val shared = changed.firstOrNull { file -> file in sharedFiles || sharedDirs.any { file.startsWith(it) } }
    if (shared != null) {
        logger.lifecycle("affected: $shared is shared by every module, so every module is checked.")
        return null
    }

    // A file belongs to the module with the longest matching directory. Files outside modules (docs, supabase,
    // content, art, tools, .github) belong to none.
    val moduleDirs =
        subprojects
            .associateBy { it.projectDir.relativeTo(rootDir).invariantSeparatorsPath + "/" }
            .entries
            .sortedByDescending { it.key.length }
    val touched = mutableSetOf<String>()
    for (file in changed) {
        moduleDirs.firstOrNull { file.startsWith(it.key) }?.let { touched += it.value.path }
    }
    val strings = Regex("""src/main/res/values[^/]*/strings\.xml$""")
    return Changes(touched, changed.any { strings.containsMatchIn(it) })
}

/** The changed modules and every module that depends on one of them, directly or not. Null means every module. */
fun affectedModules(): Set<String>? {
    val changes = changedModules() ?: return null
    // any configuration counts, test ones included
    val dependents = mutableMapOf<String, MutableSet<String>>()
    for (project in subprojects) {
        project.configurations
            .flatMap { it.dependencies.withType<ProjectDependency>() }
            .map { it.path }
            .filter { it != project.path }
            .forEach { dependents.getOrPut(it) { mutableSetOf() } += project.path }
    }
    val result = changes.modules.toMutableSet()
    val queue = ArrayDeque(changes.modules)
    while (queue.isNotEmpty()) {
        dependents[queue.removeFirst()].orEmpty().filter { result.add(it) }.forEach { queue.addLast(it) }
    }
    // StringResourcesTest in :core:testing compares every module's values/ and values-de/ strings. Only that test
    // needs to run, not the modules that use :core:testing.
    if (changes.strings) result += ":core:testing"
    return result
}

/**
 * The part of [modules] whose tests run in this shard: all of them without -Pflove.shard, else a fixed share. Modules
 * are dealt out heaviest first to the lightest shard; the weight is their screenshots (most of the time) and tests.
 */
fun inThisShard(modules: Collection<String>): Set<String> {
    val shard = providers.gradleProperty("flove.shard").orNull ?: return modules.toSet()
    val (index, count) = shard.split("/").map { it.toInt() }
    require(index in 1..count) { "flove.shard is <i>/<n> with 1 <= i <= n, not $shard" }
    val weights =
        moduleTestTask.keys.associateWith { path ->
            val dir = project(path).projectDir
            val shots = dir.resolve("screenshots").list()?.size ?: 0
            val tests = dir.resolve("src/test").walk().count { it.extension == "kt" }
            moduleWeight + shots + tests
        }
    val load = IntArray(count)
    val shardOf = mutableMapOf<String, Int>()
    for ((path, weight) in weights.entries.sortedWith(compareBy({ -it.value }, { it.key }))) {
        val lightest = load.indices.minBy { load[it] }
        load[lightest] += weight
        shardOf[path] = lightest + 1
    }
    return modules.filterTo(mutableSetOf()) { shardOf[it] == index }
}

fun taskPaths(
    modules: Collection<String>,
    tasksOf: Map<String, List<String>>,
): List<String> = modules.sorted().flatMap { module -> tasksOf[module].orEmpty().map { "$module:$it" } }

val wantsQuick = gradle.startParameter.taskNames.any { it.substringAfterLast(':') == "quickCheck" }
val wantsAffected = gradle.startParameter.taskNames.any { it.substringAfterLast(':').startsWith("affected") }

gradle.projectsEvaluated {
    val testTasks = moduleTestTask.mapValues { listOf(it.value) }
    ciLint.configure { dependsOn(taskPaths(moduleLintTasks.keys, moduleLintTasks)) }
    ciTest.configure { dependsOn(taskPaths(inThisShard(testTasks.keys), testTasks)) }
    if (wantsQuick) {
        val changes = changedModules()
        val modules = changes?.let { it.modules + if (it.strings) setOf(":core:testing") else emptySet() }
        logger.lifecycle("quickCheck: tests of " + (modules?.sorted()?.joinToString(" ") ?: "every module"))
        quickCheck.configure { dependsOn(taskPaths(modules ?: testTasks.keys, testTasks), ":app:compileDebugKotlin") }
    }
    if (wantsAffected) {
        val modules = affectedModules() ?: (moduleTestTask.keys + moduleLintTasks.keys)
        logger.lifecycle(
            if (modules.isEmpty()) {
                "affected: no module changed; only formatting, detekt and design tokens run."
            } else {
                "affected: " + modules.sorted().joinToString(" ")
            },
        )
        affectedLint.configure { dependsOn(taskPaths(modules, moduleLintTasks)) }
        affectedTest.configure { dependsOn(taskPaths(inThisShard(modules), testTasks)) }
    }
}

// Alias that runs only the English/German resource comparison (it is a unit test in :core:testing).
tasks.register("stringResourcesCheck") {
    group = "verification"
    description = "Compares values/ and values-de/ of every module."
    dependsOn(":core:testing:testDebugUnitTest")
}
