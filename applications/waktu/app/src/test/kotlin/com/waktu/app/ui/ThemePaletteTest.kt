package com.waktu.app.ui

import androidx.compose.ui.graphics.Color
import com.waktu.app.data.preferences.AppTheme
import kotlin.math.pow
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemePaletteTest {
    private data class PaletteAnchor(
        val pastel: String,
        val lightBackground: String,
        val darkBackground: String,
    )

    private val anchors = mapOf(
        AppTheme.SAKURA to PaletteAnchor("#F8D5DF", "#FFF7F9", "#26171D"),
        AppTheme.PEACH to PaletteAnchor("#FFDCC8", "#FFF8F4", "#281B16"),
        AppTheme.LAGOON to PaletteAnchor("#BFEAE5", "#F3FBFA", "#102322"),
        AppTheme.SAND to PaletteAnchor("#EFE0C5", "#FCF9F3", "#241F16"),
        AppTheme.MOONLIGHT to PaletteAnchor("#D5DCF5", "#F6F7FC", "#151A2A"),
    )

    @Test
    fun `all eight themes provide sixteen anchored light and dark schemes`() {
        val schemes = AppTheme.entries.flatMap { theme ->
            listOf(colorsFor(theme, dark = false), colorsFor(theme, dark = true))
        }
        assertEquals(16, schemes.size)

        anchors.forEach { (theme, anchor) ->
            val light = colorsFor(theme, dark = false)
            val dark = colorsFor(theme, dark = true)
            assertEquals("${theme.name} light background", anchor.lightBackground, light.background.toHex())
            assertEquals("${theme.name} light surface", anchor.lightBackground, light.surface.toHex())
            assertEquals("${theme.name} dark background", anchor.darkBackground, dark.background.toHex())
            assertEquals("${theme.name} dark surface", anchor.darkBackground, dark.surface.toHex())
            assertEquals("${theme.name} pastel container", anchor.pastel, light.primaryContainer.toHex())
            assertEquals("${theme.name} dark pastel foreground", anchor.pastel, dark.onPrimaryContainer.toHex())
        }
    }

    @Test
    fun `all sixteen schemes keep foreground roles readable on rendered surfaces`() {
        AppTheme.entries.forEach { theme ->
            listOf(false, true).forEach { dark ->
                val scheme = colorsFor(theme, dark)
                val mode = if (dark) "dark" else "light"
                val label = "${theme.name} $mode"

                val textPairs = listOf(
                    "onBackground/background" to (scheme.onBackground to scheme.background),
                    "onSurface/surface" to (scheme.onSurface to scheme.surface),
                    "onSurface/background" to (scheme.onSurface to scheme.background),
                    "onSurfaceVariant/background" to (scheme.onSurfaceVariant to scheme.background),
                    "onSurfaceVariant/surface" to (scheme.onSurfaceVariant to scheme.surface),
                    "onSurfaceVariant/surfaceVariant" to (scheme.onSurfaceVariant to scheme.surfaceVariant),
                    "onSurfaceVariant/surfaceContainerLow" to (scheme.onSurfaceVariant to scheme.surfaceContainerLow),
                    "onSurfaceVariant/surfaceContainer" to (scheme.onSurfaceVariant to scheme.surfaceContainer),
                    "onSurfaceVariant/surfaceContainerHigh" to (scheme.onSurfaceVariant to scheme.surfaceContainerHigh),
                    "onSurfaceVariant/surfaceContainerHighest" to (
                        scheme.onSurfaceVariant to scheme.surfaceContainerHighest
                    ),
                    "onSurface/surfaceContainer" to (scheme.onSurface to scheme.surfaceContainer),
                    "onSurface/surfaceContainerHigh" to (scheme.onSurface to scheme.surfaceContainerHigh),
                    "primary/background" to (scheme.primary to scheme.background),
                    "primary/surface" to (scheme.primary to scheme.surface),
                    "primary/surfaceContainer" to (scheme.primary to scheme.surfaceContainer),
                    "primary/surfaceContainerHigh" to (scheme.primary to scheme.surfaceContainerHigh),
                    "onPrimary/primary" to (scheme.onPrimary to scheme.primary),
                    "onPrimaryContainer/primaryContainer" to (
                        scheme.onPrimaryContainer to scheme.primaryContainer
                    ),
                    "secondary/background" to (scheme.secondary to scheme.background),
                    "onSecondary/secondary" to (scheme.onSecondary to scheme.secondary),
                    "onSecondaryContainer/secondaryContainer" to (
                        scheme.onSecondaryContainer to scheme.secondaryContainer
                    ),
                    "tertiary/background" to (scheme.tertiary to scheme.background),
                    "onTertiary/tertiary" to (scheme.onTertiary to scheme.tertiary),
                    "onTertiaryContainer/tertiaryContainer" to (
                        scheme.onTertiaryContainer to scheme.tertiaryContainer
                    ),
                    "error/background" to (scheme.error to scheme.background),
                    "error/surface" to (scheme.error to scheme.surface),
                    "onError/error" to (scheme.onError to scheme.error),
                    "onErrorContainer/errorContainer" to (scheme.onErrorContainer to scheme.errorContainer),
                    "inverseOnSurface/inverseSurface" to (scheme.inverseOnSurface to scheme.inverseSurface),
                    "inversePrimary/inverseSurface" to (scheme.inversePrimary to scheme.inverseSurface),
                )
                textPairs.forEach { (rolePair, colors) ->
                    assertContrast(label, rolePair, colors.first, colors.second, 4.5)
                }

                val controlPairs = listOf(
                    "outline/background" to (scheme.outline to scheme.background),
                    "outline/surface" to (scheme.outline to scheme.surface),
                    "outline/surfaceContainer" to (scheme.outline to scheme.surfaceContainer),
                    "outline/surfaceContainerHigh" to (scheme.outline to scheme.surfaceContainerHigh),
                )
                controlPairs.forEach { (rolePair, colors) ->
                    assertContrast(label, rolePair, colors.first, colors.second, 3.0)
                }
                assertContrast(
                    label,
                    "outlineVariant/background divider",
                    scheme.outlineVariant,
                    scheme.background,
                    1.5,
                )
            }
        }
    }

    private fun assertContrast(
        label: String,
        rolePair: String,
        foreground: Color,
        background: Color,
        minimum: Double,
    ) {
        val ratio = contrast(foreground, background)
        assertTrue(
            "$label $rolePair contrast %.2f is below %.1f".format(ratio, minimum),
            ratio >= minimum,
        )
    }

    private fun contrast(first: Color, second: Color): Double {
        val brighter = maxOf(first.luminance(), second.luminance())
        val darker = minOf(first.luminance(), second.luminance())
        return (brighter + 0.05) / (darker + 0.05)
    }

    private fun Color.luminance(): Double {
        val r = channel(red)
        val g = channel(green)
        val b = channel(blue)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    private fun channel(value: Float): Double {
        val srgb = value.toDouble()
        return if (srgb <= 0.04045) {
            srgb / 12.92
        } else {
            ((srgb + 0.055) / 1.055).pow(2.4)
        }
    }

    private fun Color.toHex(): String =
        "#%02X%02X%02X".format(
            (red * 255).roundToInt(),
            (green * 255).roundToInt(),
            (blue * 255).roundToInt(),
        )
}
