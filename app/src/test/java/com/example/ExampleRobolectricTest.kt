package com.example

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Fast, deterministic JVM verification of core Android resources and manifest configuration
 * without requiring Robolectric to download 150 MB Android runtime jars at test time.
 */
class ExampleRobolectricTest {

  private fun resolveAppFile(relativePath: String): File {
    val candidates = listOf(
      File(relativePath),
      File("app", relativePath)
    )
    return candidates.firstOrNull { it.isFile }
      ?: error("Unable to locate $relativePath from working directory ${File(".").absolutePath}")
  }

  @Test
  fun `read string from context`() {
    val stringsFile = resolveAppFile("src/main/res/values/strings.xml")
    val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(stringsFile)
    val nodes = doc.getElementsByTagName("string")

    var appName: String? = null
    for (i in 0 until nodes.length) {
      val element = nodes.item(i)
      val nameAttr = element.attributes?.getNamedItem("name")?.nodeValue
      if (nameAttr == "app_name") {
        appName = element.textContent
        break
      }
    }

    assertNotNull("Expected app_name in strings.xml", appName)
    assertEquals("LiquidGlassGemini", appName)
  }

  @Test
  fun `manifest keeps overlay service enabled without hijacking google assist`() {
    val manifestText = resolveAppFile("src/main/AndroidManifest.xml").readText()
    assertTrue(manifestText.contains("com.liquidglass.gemini.service.LiquidGlassOverlayService"))
    assertFalse(manifestText.contains("android.intent.action.ASSIST"))
    assertFalse(manifestText.contains("android.intent.action.VOICE_COMMAND"))
  }
}
