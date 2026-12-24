package com.waktu.app.ui

import java.io.File
import java.security.MessageDigest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SurahCalligraphyManifestTest {
    private val directory = File("src/main/assets/quran/surah")
    private val manifest = Json
        .parseToJsonElement(File(directory, "manifest.json").readText())
        .jsonObject

    @Test
    fun `manifest covers all 114 surahs exactly once`() {
        assertEquals(114, manifest.getValue("count").jsonPrimitive.int)
        val images = manifest.getValue("images").jsonArray
        assertEquals(114, images.size)
        val numbers = images.map { it.jsonObject.getValue("number").jsonPrimitive.int }
        assertEquals((1..114).toList(), numbers)
        val files = images.map { it.jsonObject.getValue("file").jsonPrimitive.content }
        assertEquals(114, files.toSet().size)
        assertEquals(
            (1..114).map { "%03d.png".format(it) }.toSet(),
            files.toSet(),
        )
    }

    @Test
    fun `every bundled image matches its manifest hash and dimensions`() {
        for (element in manifest.getValue("images").jsonArray) {
            val image = element.jsonObject
            val number = image.getValue("number").jsonPrimitive.int
            val file = File(directory, image.getValue("file").jsonPrimitive.content)
            assertTrue("missing surah $number", file.isFile)
            assertEquals("surah $number width", 960, pngDimension(file, 16))
            assertEquals("surah $number height", 742, pngDimension(file, 20))
            assertEquals(
                "surah $number sha256",
                image.getValue("sha256").jsonPrimitive.content,
                file.sha256(),
            )
        }
    }

    @Test
    fun `every image records the same complete licence and source`() {
        for (element in manifest.getValue("images").jsonArray) {
            val image = element.jsonObject
            assertEquals("CC BY-SA 4.0", image.getValue("license").jsonPrimitive.content)
            assertEquals(
                "https://creativecommons.org/licenses/by-sa/4.0",
                image.getValue("licenseUrl").jsonPrimitive.content,
            )
            assertEquals("true", image.getValue("attributionRequired").jsonPrimitive.content)
            assertTrue(
                image.getValue("descriptionUrl").jsonPrimitive.content.startsWith(
                    "https://commons.wikimedia.org/wiki/File:Surah_",
                ),
            )
        }
    }

    private fun File.sha256(): String {
        val digest = MessageDigest.getInstance("SHA-256")
        inputStream().use { stream ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val read = stream.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun pngDimension(file: File, offset: Int): Int {
        val header = file.inputStream().use { it.readNBytes(24) }
        return ((header[offset].toInt() and 0xff) shl 24) or
            ((header[offset + 1].toInt() and 0xff) shl 16) or
            ((header[offset + 2].toInt() and 0xff) shl 8) or
            (header[offset + 3].toInt() and 0xff)
    }
}
