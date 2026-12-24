package com.waktu.app.ui

import java.io.BufferedReader
import java.io.InputStream
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

internal data class QuranChapter(val name: String, val arabic: String, val start: Int, val count: Int)
internal data class QuranVerse(val surah: Int, val ayat: Int, val text: String, val page: Int) {
    val key = "$surah:$ayat"
}

internal class QuranEdition(val chapters: List<QuranChapter>, val verses: List<QuranVerse>) {
    companion object {
        fun load(metadata: InputStream, text: BufferedReader): QuranEdition {
            // Both inputs are immutable, packaged Tanzil assets, never imported documents.
            val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(metadata)
            fun elements(tag: String) = doc.getElementsByTagName(tag).let { nodes ->
                List(nodes.length) { nodes.item(it) as Element }
            }
            fun Element.number(attribute: String) = getAttribute(attribute).toInt()
            val chapters = elements("sura").map {
                QuranChapter(it.getAttribute("tname"), it.getAttribute("name"), it.number("start"), it.number("ayas"))
            }
            val starts = elements("page").associate {
                (it.number("sura") to it.number("aya")) to it.number("index")
            }
            var page = 0
            val verses = text.lineSequence().filter { it.firstOrNull()?.isDigit() == true }.mapIndexed { i, line ->
                val parts = line.split('|', limit = 3)
                val surah = parts[0].toInt()
                val ayat = parts[1].toInt()
                val chapter = chapters[surah - 1]
                require(ayat in 1..chapter.count && chapter.start + ayat == i + 1)
                page = starts[surah to ayat] ?: page
                require(page in 1..604 && parts[2].isNotBlank())
                QuranVerse(surah, ayat, parts[2], page)
            }.toList()
            require(chapters.size == 114 && verses.size == 6236 && page == 604)
            return QuranEdition(chapters, verses)
        }
    }
}
