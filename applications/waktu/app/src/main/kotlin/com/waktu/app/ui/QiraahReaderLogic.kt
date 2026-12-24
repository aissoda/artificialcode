package com.waktu.app.ui

/**
 * Pure reader decisions kept out of Compose so they can be tested on the host: the local Quran
 * light surface, brightness limits, draggable-control bounds and Quran verse-end markers.
 */
object QiraahReaderLogic {
    const val MIN_BRIGHTNESS = 0.25f
    const val SURAH_IMAGE_WIDTH = 960f
    const val SURAH_IMAGE_HEIGHT = 742f
    const val SURAH_IMAGE_ASPECT = SURAH_IMAGE_WIDTH / SURAH_IMAGE_HEIGHT

    private val ARABIC_INDIC = charArrayOf('٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩')

    private val BASMALAH_OPENINGS = listOf(
        "بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ",
        "بِّسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ",
    )

    /**
     * Display-only split of the opening Bismillah from a surah's first ayah. The source asset is
     * never rewritten: Al-Fatihah keeps its numbered first ayah and At-Tawbah has no opening.
     */
    fun opening(surah: Int, ayah: Int, text: String): Pair<String, String>? {
        if (ayah != 1 || surah == 1 || surah == 9) return null
        val opening = BASMALAH_OPENINGS.firstOrNull { text.startsWith("$it ") } ?: return null
        return opening to text.removePrefix(opening).trimStart()
    }

    /** Quranic end-of-ayah sign followed by the ayah number in Arabic-Indic digits. */
    fun verseEndMarker(number: Int): String = "۝" + arabicIndic(number)

    fun arabicIndic(number: Int): String {
        val digits = number.coerceAtLeast(0).toString()
        return buildString(digits.length) {
            digits.forEach { digit -> append(ARABIC_INDIC[digit - '0']) }
        }
    }

    /** The Quran surface is always light for this release, regardless of the chosen app mode. */
    fun quranSurfaceDark(quran: Boolean, selectedDark: Boolean): Boolean =
        if (quran) false else selectedDark

    /** Reader-only brightness: 1 keeps the surface unchanged, the floor stays readable in bed. */
    fun clampBrightness(value: Float): Float = when {
        !value.isFinite() -> 1f
        else -> value.coerceIn(MIN_BRIGHTNESS, 1f)
    }

    /** Keeps a dragged control fully inside the reachable width/height. */
    fun clampOffset(value: Float, maximum: Float): Float = when {
        !value.isFinite() -> 0f
        maximum <= 0f -> 0f
        else -> value.coerceIn(0f, maximum)
    }

    /** Reader controls fade when idle but stay fully legible on interaction or high contrast. */
    fun exitOpacity(active: Boolean): Float = if (active) 1f else 0.55f

    fun dockOpacity(focus: Boolean, active: Boolean): Float =
        if (focus || active) 1f else 0.8f

    fun assetName(surah: Int): String = "quran/surah/%03d.png".format(surah)
}
