package com.waktu.app.ui

import java.io.File
import java.security.MessageDigest
import org.junit.Assert.assertEquals
import org.junit.Test

class QuranEditionTest {
    @Test fun bundledEditionMatchesPublisherAndEveryPageHasAnAnchor() {
        val dir = File("src/main/assets/quran")
        fun digest(name: String) = MessageDigest.getInstance("SHA-256")
            .digest(dir.resolve(name).readBytes()).joinToString("") { "%02x".format(it) }
        assertEquals("bf4f57b968d03f4131c070b1e285da9be0e0a108a21c910e872801ca273312c8", digest("uthmani.txt"))
        assertEquals("8867c1d88191472adec9db694b3cd9f135b1a2ef580574d32cf888dcb22c5c7a", digest("quran-data.xml"))
        val edition = dir.resolve("quran-data.xml").inputStream().use { metadata ->
            dir.resolve("uthmani.txt").bufferedReader().use { QuranEdition.load(metadata, it) }
        }
        assertEquals(114, edition.chapters.size)
        assertEquals(6236, edition.verses.size)
        assertEquals((1..604).toList(), edition.verses.map { it.page }.distinct())
        assertEquals("2:1", edition.verses[7].key)
        assertEquals("114:6", edition.verses.last().key)
        assertEquals("112:1", edition.verses.first { it.page == 604 }.key)
    }
}
