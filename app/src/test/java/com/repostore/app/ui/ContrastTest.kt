package com.repostore.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.compositeOver
import com.repostore.app.ui.navigation.*
import com.repostore.app.ui.theme.*
import org.junit.Assert.assertTrue
import org.junit.Test

class ContrastTest {
    private fun readable(name: String, foreground: Color, background: Color) {
        val a = foreground.luminance()
        val b = background.luminance()
        val ratio = (maxOf(a, b) + .05f) / (minOf(a, b) + .05f)
        assertTrue("$name contrast $ratio", ratio >= 4.5f)
    }

    @Test fun accentsMatchTheAppsTickets() {
        assertTrue(TagColors == listOf(MatteGreen,MatteBlue,MattePink))
        assertTrue(tabScheme(Tab.Web).primary == TagColors[1])
        assertTrue(tabScheme(Tab.Games).primary == TagColors[2])
        for (tab in Tab.entries) {
            assertTrue(tabScheme(tab).primary in TagColors)
            assertTrue(tabScheme(tab).secondaryContainer in TagColors)
        }
    }

    @Test fun allTabsUseTheSameMatteBackground() {
        for (tab in Tab.entries) {
            val colors = tabScheme(tab)
            assertTrue(tab.title, colors.background == Color(0xFF19191B))
            readable(tab.title, colors.onBackground, colors.background)
            readable(tab.title, colors.onSurfaceVariant, colors.background)
        }
    }

    @Test fun searchBarsAndFeaturedPanelsUseAppsCharcoal() {
        val charcoal = Color(0xFF353535)
        for (tab in Tab.entries) {
            val colors = tabScheme(tab)
            assertTrue(tab.title, colors.surfaceContainerHigh == charcoal)
            if (tab == Tab.Web || tab == Tab.Games) assertTrue(tab.title, colors.surface == charcoal)
            readable(tab.title, colors.onSurface, charcoal)
            readable(tab.title, colors.onSurfaceVariant, charcoal)
        }
    }

    @Test fun matteGrainIsStableAndSubtle() {
        val samples = mattePixels()
        assertTrue(samples.contentEquals(mattePixels()))
        assertTrue(samples.distinct().size > 1)
        assertTrue(samples.all { (it and 255) in 25..29 && (it ushr 24) == 255 })
    }

    @Test fun darkScreenText() {
        for (tab in Tab.entries) {
            val name = tab.title
            val colors=palette(tab)
            with(colors) {
                readable("$name screen and search history", onBackground, background)
                for (base in listOf(background, surface, surfaceContainerHigh, surfaceContainerHighest)) {
                    readable("$name titles and body", onSurface, base)
                    readable("$name stats, placeholders and disabled actions", onSurfaceVariant, base)
                    readable("$name links and secondary actions", primary, base)
                    readable("$name metadata", tertiary, base)
                    readable("$name errors", error, base)
                }
            }
        }
    }

    @Test fun gamesPaletteIsReadable() {
        with(com.repostore.app.ui.screens.gameScheme) {
            for (base in listOf(background,surface)) {
                readable("Game titles",onSurface,base)
                readable("Game metadata",onSurfaceVariant,base)
                readable("Game labels",primary,base)
                readable("Game genre",secondaryContainer,base)
            }
            readable("View game",onPrimary,primary)
        }
    }

    @Test fun portalTextAndButtonContrast() {
        with(com.repostore.app.ui.screens.portalScheme) {
            for (base in listOf(background,surface)) {
                readable("Portal names",onSurface,base)
                readable("Portal domains",onSurfaceVariant,base)
                readable("Portal actions",primary,base)
            }
            readable("Open and sort buttons",onPrimary,primary)
        }
    }

    @Test fun accountProfileContrast() {
        readable("Profile and counters", Ink, MatteGreen)
        readable("Sign in", MatteGreen, Ink)
    }

    @Test fun accountSettingsContrast() {
        for (bg in listOf(Ink, Night.surface)) {
            readable("Account labels", Night.onSurface, bg)
            readable("Account supporting text", Night.onSurfaceVariant, bg)
            readable("Account controls", Night.primary, bg)
            readable("Account headings", MatteBlue, bg)
            readable("Account errors", Night.error, bg)
        }
    }

    @Test fun typeScale() {
        with(storeTypography()) {
            val styles = listOf(displayLarge, displayMedium, displaySmall, headlineLarge, headlineMedium,
                headlineSmall, titleLarge, titleMedium, titleSmall, bodyLarge, bodyMedium, bodySmall,
                labelLarge, labelMedium, labelSmall)
            assertTrue(styles.map { it.fontSize.value }.toSet() == setOf(30f,20f,16f,14f,12f))
        }
    }

    @Test fun dockSelectionStaysWhite() {
        assertTrue(DockSelection == Color.White)
        readable("Selected tab", Ink, DockSelection)
    }

    @Test fun dockIconsOverBrightArtwork() {
        assertTrue(kotlin.math.abs(DockTint.alpha - .73f) < .003f)
        assertTrue(DockFallback == DockTint)
        for (art in Tab.entries.map { tabScheme(it).secondaryContainer } + listOf(Color.White, Color.Yellow, Color.Cyan, Color.Black)) {
            readable("Frosted dock", DockForeground, DockTint.compositeOver(art))
            readable("Reduced blur dock", DockForeground, DockFallback.compositeOver(art))
        }

    }

    @Test fun hardwareAcceleratedAndroid12AndLaterUseProgressiveBlur() {
        for (api in 31..37) assertTrue(supportsDockBlur(api, accelerated=true))
    }

    @Test fun legacyAndSoftwareRenderingUseTheFallback() {
        for (api in 26..30) assertTrue(!supportsDockBlur(api, accelerated=true))
        for (api in 26..37) assertTrue(!supportsDockBlur(api, accelerated=false))
    }

    @Test fun blurIntensityChangesLinearlyInBothDirections() {
        for (i in 0..100) {
            val position = i / 100f
            assertTrue(edgeIntensity(position, false) == position)
            assertTrue(kotlin.math.abs(edgeIntensity(position, true) - (100-i)/100f) < .00001f)
        }
    }

    @Test fun deckAndDockAccents() {
        for (color in TagColors) readable("Ticket and indicator",Ink,color)
    }

    @Test fun fixedFillLabels() {
        for(tab in Tab.entries) {
            val colors=palette(tab)
            readable("$tab button",colors.onPrimaryContainer,colors.primaryContainer)
            readable("$tab marker, chip and feature",Ink,colors.secondaryContainer)
            readable("$tab italic heading",colors.primary,colors.background)
            readable("$tab link",colors.primary,colors.surface)
        }
    }
}
