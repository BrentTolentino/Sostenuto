package com.music.bitchord.desktop

import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Guards the user-visible string catalogues against upstream brand words returning. */
class SostenutoBrandTest {

    // These two desktop strings tell people to finish signing in on the external
    // Android ReChord phone app, which is a different, real app; renaming it would
    // send them looking for a Sostenuto phone app that does not exist.
    private val allowedBrandKeys = setOf("auto_login_subtitle")

    private val brandWords = Regex("""(?<![A-Za-z])(?:brio|rechord|bitchord)(?![A-Za-z])""", RegexOption.IGNORE_CASE)

    @Test
    fun `no catalogue value shows an upstream brand`() {
        val offenders = mutableListOf<String>()
        catalogues().forEach { (relativePath, file) ->
            stringsIn(file).forEach { (key, value) ->
                if (key !in allowedBrandKeys && brandWords.containsMatchIn(value)) {
                    offenders += "$relativePath:$key=$value"
                }
            }
        }
        assertTrue(offenders.isEmpty(), "upstream brand words remain: $offenders")
    }

    @Test
    fun `app name is Sostenuto wherever it is defined`() {
        val names = catalogues().flatMap { (relativePath, file) ->
            stringsIn(file)
                .filter { (key, _) -> key == "app_name" }
                .map { (_, value) -> relativePath to value }
        }
        assertTrue(names.isNotEmpty(), "expected app_name in the desktop catalogues")
        names.forEach { (relativePath, value) ->
            assertEquals("Sostenuto", value, relativePath)
        }
    }

    @Test
    fun `catalogue set is complete and well formed`() {
        val all = catalogues()
        assertEquals(33, all.count { it.first.startsWith("desktopApp/") }, "desktop catalogue count")
        assertEquals(19, all.count { it.first.startsWith("sharedUi/") }, "sharedUi catalogue count")
        // Parsing happens inside stringsIn, so visiting every file proves well-formedness.
        all.forEach { (_, file) -> stringsIn(file) }
    }

    private fun catalogues(): List<Pair<String, File>> {
        val root = generateSequence(File(System.getProperty("user.dir")).absoluteFile) { it.parentFile }
            .firstOrNull { File(it, "desktopApp/src/main/resources/strings").isDirectory }
            ?: error("Could not find Sostenuto repository root from ${System.getProperty("user.dir")}")
        val desktopDir = File(root, "desktopApp/src/main/resources/strings")
        val desktop = desktopDir.listFiles { file -> file.isFile && file.name.endsWith(".xml") }
            .orEmpty()
            .sortedBy { it.name }
            .map { "desktopApp/src/main/resources/strings/${it.name}" to it }
        val sharedRoot = File(root, "sharedUi/src/commonMain/composeResources")
        val shared = sharedRoot.listFiles { file -> file.isDirectory && file.name.startsWith("values") }
            .orEmpty()
            .sortedBy { it.name }
            .mapNotNull { dir ->
                val strings = File(dir, "strings.xml")
                if (strings.isFile) {
                    "sharedUi/src/commonMain/composeResources/${dir.name}/strings.xml" to strings
                } else {
                    null
                }
            }
        return desktop + shared
    }

    private fun stringsIn(file: File): List<Pair<String, String>> {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            setFeature("http://xml.org/sax/features/external-general-entities", false)
            setFeature("http://xml.org/sax/features/external-parameter-entities", false)
            isXIncludeAware = false
            isExpandEntityReferences = false
        }
        val document = factory.newDocumentBuilder().parse(file)
        val nodes = document.getElementsByTagName("string")
        return (0 until nodes.length).map { index ->
            val element = nodes.item(index) as Element
            element.getAttribute("name") to element.textContent
        }
    }
}
