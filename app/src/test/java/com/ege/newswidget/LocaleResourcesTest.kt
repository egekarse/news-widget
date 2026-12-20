package com.ege.newswidget

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

class LocaleResourcesTest {
    private val argument = Regex("%(?:[0-9]+\\$)?[dsf]")

    private fun signatures(directory: String): Map<String, List<String>> {
        val file = File("src/main/res/$directory/strings.xml")
        val parser = DocumentBuilderFactory.newInstance().apply {
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        }.newDocumentBuilder()
        val entries = parser.parse(file).documentElement.childNodes
        val result = mutableMapOf<String, List<String>>()
        fun record(key: String, text: String) {
            assertTrue("$directory: $key", text.isNotBlank() && key !in result)
            result[key] = argument.findAll(text).map { it.value }.sorted().toList()
        }
        for (i in 0 until entries.length) {
            val entry = entries.item(i) as? Element ?: continue
            val key = entry.getAttribute("name")
            if (entry.tagName == "plurals") {
                val quantities = entry.getElementsByTagName("item")
                for (j in 0 until quantities.length) {
                    val item = quantities.item(j) as Element
                    record(key + "/" + item.getAttribute("quantity"), item.textContent)
                }
            } else record(key, entry.textContent)
        }
        return result
    }

    @Test fun appLabelsAndControlsUseIconsInsteadOfEmoji() {
        val emoji = Regex("""[\x{1F000}-\x{1FAFF}\x{FE0F}\x{20E3}]""")
        File("src/main").walkTopDown().filter {
            it.extension == "kt" || it.name == "strings.xml"
        }.forEach { file ->
            assertTrue("Use a vector icon in $file", !emoji.containsMatchIn(file.readText()))
        }
    }

    @Test fun englishAndTurkishProvideMatchingStringsAndArguments() {
        val en = signatures("values")
        val tr = signatures("values-tr")
        for (key in en.keys + tr.keys) assertEquals(key, en[key], tr[key])
    }
}
