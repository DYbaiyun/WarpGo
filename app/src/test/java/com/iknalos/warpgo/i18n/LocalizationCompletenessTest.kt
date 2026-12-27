package com.iknalos.warpgo.i18n

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** Every locale must carry every UI string, with the same format placeholders. */
class LocalizationCompletenessTest {
    private fun resDir(): File {
        val candidates = listOf(File("src/main/res"), File("app/src/main/res"))
        return candidates.firstOrNull { it.isDirectory } ?: error("res directory not found")
    }

    private fun read(folder: File): Map<String, String> {
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(folder, "strings.xml"))
        val nodes = document.getElementsByTagName("string")
        val out = LinkedHashMap<String, String>()
        for (i in 0 until nodes.length) {
            val e = nodes.item(i) as Element
            out[e.getAttribute("name")] = e.textContent
        }
        return out
    }

    private fun placeholders(s: String): List<String> =
        Regex("%[0-9]+\\$[sd]|%%").findAll(s).map { it.value }.sorted().toList()

    @Test
    fun allEighteenLocalesHaveCompleteMatchingStrings() {
        val res = resDir()
        val base = read(File(res, "values"))
        val folders = res.listFiles { f -> f.isDirectory && f.name.startsWith("values-") && File(f, "strings.xml").exists() }
            ?.filter { it.name != "values-night" } ?: emptyList()
        assertTrue("Expected 17 translated locales plus base", folders.size == 17)
        assertTrue("Base needs a substantial UI string catalog", base.size > 200)
        for (folder in folders) {
            val target = read(folder)
            assertEquals("${folder.name} is missing/extra keys", base.keys, target.keys)
            for ((key, value) in base) {
                val translated = target.getValue(key)
                assertFalse("${folder.name}:$key is empty", translated.isBlank())
                assertEquals(
                    "${folder.name}:$key placeholder mismatch",
                    placeholders(value),
                    placeholders(translated),
                )
            }
        }
    }
}
