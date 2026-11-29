package io.github.tweeter042.alarmclock.feature.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * English and Thai resources match: every translatable string, plural and array exists in both,
 * with the same placeholders, and every name has this module's prefix.
 */
class StringsParityTest {
    private data class Entry(val tag: String, val translatable: Boolean, val texts: List<String>)

    private fun read(path: String): Map<String, Entry> {
        val file = File(path)
        assertTrue("$path not found (tests run in the module directory)", file.exists())
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val root = document.documentElement
        val out = linkedMapOf<String, Entry>()
        val children = root.childNodes
        for (i in 0 until children.length) {
            val node = children.item(i) as? Element ?: continue
            val texts = when (node.tagName) {
                "string" -> listOf(node.textContent)
                else -> (0 until node.childNodes.length).mapNotNull { (node.childNodes.item(it) as? Element)?.textContent }
            }
            out[node.getAttribute("name")] = Entry(node.tagName, node.getAttribute("translatable") != "false", texts)
        }
        return out
    }

    private val english = read("src/main/res/values/strings.xml")
    private val thai = read("src/main/res/values-th/strings.xml")
    private val placeholder = Regex("%\\d\\$[sd]")

    @Test
    fun everyNameHasTheModulePrefix() {
        (english.keys + thai.keys).forEach { assertTrue(it, it.startsWith("settings_")) }
    }

    @Test
    fun thaiHasEveryTranslatableResourceAndNothingElse() {
        val translatable = english.filterValues { it.translatable }.keys
        assertEquals(emptySet<String>(), translatable - thai.keys)
        assertEquals(emptySet<String>(), thai.keys - translatable)
    }

    @Test
    fun placeholdersMatch() {
        english.filterValues { it.translatable }.forEach { (name, en) ->
            val th = thai.getValue(name)
            assertEquals("$name kind", en.tag, th.tag)
            when (en.tag) {
                "string" -> assertEquals(name, placeholder.findAll(en.texts.single()).map { it.value }.toSet(), placeholder.findAll(th.texts.single()).map { it.value }.toSet())
                "string-array" -> assertEquals("$name items", en.texts.size, th.texts.size)
                "plurals" -> {
                    val enArgs = en.texts.flatMap { t -> placeholder.findAll(t).map { it.value } }.toSet()
                    th.texts.forEach { t -> assertTrue(name, placeholder.findAll(t).all { it.value in enArgs }) }
                }
            }
        }
    }

    @Test
    fun thaiPluralsUseOnlyOther() {
        val plurals = File("src/main/res/values-th/strings.xml").readText()
        assertTrue(!plurals.contains("quantity=\"one\""))
    }
}
