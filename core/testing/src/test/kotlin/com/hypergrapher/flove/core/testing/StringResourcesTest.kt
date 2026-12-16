package com.hypergrapher.flove.core.testing

import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Every module's `values/strings.xml` and `values-de/strings.xml` must agree (docs/design/08-i18n.md §5):
 * same keys, same placeholders, and no German text that is a forgotten copy of the English.
 * Adding Turkish later means adding "tr" to [locales] and nothing else.
 */
class StringResourcesTest {
    private val locales = listOf("de")

    private data class Entry(
        val kind: String,
        val text: String,
    )

    private val root = File(requireNotNull(System.getProperty("flove.rootDir")) { "flove.rootDir is not set" })

    private fun resDirs(): List<File> =
        root
            .walkTopDown()
            .onEnter { it.name !in SKIPPED_DIRS }
            .filter { it.isDirectory && it.name == "res" && it.parentFile.name == "main" }
            .toList()

    private fun parse(file: File): Map<String, Entry> {
        if (!file.exists()) return emptyMap()
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val out = linkedMapOf<String, Entry>()
        val nodes = doc.documentElement.childNodes
        for (i in 0 until nodes.length) {
            val el = nodes.item(i) as? Element
            if (el != null && el.getAttribute("translatable") != "false") {
                out[el.getAttribute("name")] = Entry(el.tagName, el.textContent.trim())
            }
        }
        return out
    }

    private fun placeholders(text: String): List<String> =
        Regex("%(\\d+\\$)?[sdfx]")
            .findAll(text)
            .map { it.value }
            .sorted()
            .toList()

    @Test
    fun foundAtLeastOneModuleWithStrings() {
        assertTrue("no strings.xml found under $root", resDirs().any { File(it, "values/strings.xml").exists() })
    }

    @Test
    fun localesAgreeWithEnglish() {
        val problems = mutableListOf<String>()
        for (res in resDirs()) {
            val english = parse(File(res, "values/strings.xml"))
            for (locale in locales) {
                val other = parse(File(res, "values-$locale/strings.xml"))
                val where = "${res.parentFile.parentFile.parentFile.name}/values-$locale"
                problems += compare(where, english, other)
            }
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    private fun compare(
        where: String,
        english: Map<String, Entry>,
        other: Map<String, Entry>,
    ): List<String> {
        val problems = mutableListOf<String>()
        (english.keys - other.keys).forEach { problems += "$where: missing '$it'" }
        (other.keys - english.keys).forEach { problems += "$where: '$it' has no English original" }
        for ((key, en) in english) {
            val tr = other[key] ?: continue
            problems += checkEntry(where, key, en, tr)
        }
        return problems
    }

    private fun checkEntry(
        where: String,
        key: String,
        en: Entry,
        tr: Entry,
    ): List<String> {
        val problems = mutableListOf<String>()
        if (placeholders(en.text) != placeholders(tr.text)) {
            problems += "$where: placeholders of '$key' differ (${en.text} / ${tr.text})"
        }
        if (isForgottenCopy(key, en, tr)) {
            problems += "$where: '$key' is identical to English (forgotten translation?)"
        }
        return problems
    }

    private fun isForgottenCopy(
        key: String,
        en: Entry,
        tr: Entry,
    ): Boolean {
        val longEnough = en.text.split(Regex("\\s+")).size > MAX_SHARED_WORDS
        return en.kind == "string" && tr.text == en.text && longEnough && key !in ALLOW_IDENTICAL
    }

    private companion object {
        /** Keys that are the same in every language on purpose. */
        const val MAX_SHARED_WORDS = 3
        val ALLOW_IDENTICAL = emptySet<String>()
        val SKIPPED_DIRS = setOf("build", "build-logic", ".gradle", "node_modules")
    }
}
