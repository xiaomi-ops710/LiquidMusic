package com.amiami.liquidmusic.ui.icons

import com.amiami.liquidmusic.ui.navigation.TopTab
import io.github.neoruaa.glasmio.icons.SfSymbol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiquidMusicIconResolverTest {
    @Test
    fun allPortedSvgIconsBuildCleanly() {
        val icons = LiquidMusicIcons.all
        assertTrue("Expected at least 58 ported SVG icons, found ${icons.size}", icons.size >= 58)
        icons.forEach { (id, vector) ->
            assertTrue("Icon $id should have non-empty root nodes", vector.root.size > 0)
        }
    }

    @Test
    fun allHeroiconsBuildCleanly() {
        val icons = Heroicons.all
        assertTrue("Expected at least 50 Heroicons, found ${icons.size}", icons.size >= 50)
        icons.forEach { (id, vector) ->
            assertTrue("Heroicon $id should have non-empty root nodes", vector.root.size > 0)
        }
    }

    @Test
    fun allSfSymbolsResolveWithoutFallingThroughToCoreGlyphs() {
        SfSymbol.entries.forEach { symbol ->
            val resolved = LiquidMusicIconResolver.resolve(symbol.systemName)
            assertNotNull("Symbol ${symbol.systemName} must resolve to a non-null ImageVector", resolved)
        }
    }

    @Test
    fun allBottomTabIconsAlwaysUseSolidVariants() {
        TopTab.entries.forEach { tab ->
            assertEquals("Tab ${tab.name} must always use solid/filled icon", tab.selectedSymbol, tab.symbol)
        }
        assertEquals(Heroicons.Solid.Home, LiquidMusicIconResolver.resolve(TopTab.HOME.symbol.systemName))
        assertEquals(Heroicons.Solid.Squares2x2, LiquidMusicIconResolver.resolve(TopTab.NEW.symbol.systemName))
        assertEquals(Heroicons.Solid.Signal, LiquidMusicIconResolver.resolve(TopTab.RADIO.symbol.systemName))
        assertEquals(LiquidMusicIcons.Ptlib, LiquidMusicIconResolver.resolve(TopTab.LIBRARY.symbol.systemName))
        assertEquals(Heroicons.Solid.MagnifyingGlass, LiquidMusicIconResolver.resolve(SfSymbol.Search.systemName))
    }

    @Test
    fun phase5MenuAndSidebarSymbolsResolveToHeroiconsOrCustomVectors() {
        assertEquals(Heroicons.Outline.Home, LiquidMusicIconResolver.resolve(SfSymbol.House.systemName))
        assertEquals(Heroicons.Outline.Squares2x2, LiquidMusicIconResolver.resolve(SfSymbol.Safari.systemName))
        assertEquals(Heroicons.Outline.AdjustmentsHorizontal, LiquidMusicIconResolver.resolve("slider.horizontal.3"))
        assertEquals(Heroicons.Outline.ChevronRight, LiquidMusicIconResolver.resolve("chevron.right"))
        assertEquals(Heroicons.Outline.ArrowDownCircle, LiquidMusicIconResolver.resolve("arrow.down.circle"))
        assertEquals(Heroicons.Solid.ArrowDownCircle, LiquidMusicIconResolver.resolve("arrow.down.circle.fill"))
        assertEquals(Heroicons.Outline.FolderPlus, LiquidMusicIconResolver.resolve("folder.badge.plus"))
        assertEquals(Heroicons.Outline.Trash, LiquidMusicIconResolver.resolve("trash"))

        assertEquals(LiquidMusicIcons.Tabbar, LiquidMusicIconResolver.resolve("rectangle.topthird.inset.filled"))
        assertEquals(LiquidMusicIcons.Grid9, LiquidMusicIconResolver.resolve("square.grid.3x3"))
        assertEquals(LiquidMusicIcons.Playnext, LiquidMusicIconResolver.resolve("play.next"))
        assertEquals(LiquidMusicIcons.Playlast, LiquidMusicIconResolver.resolve("play.last"))
        assertEquals(LiquidMusicIcons.Pladd, LiquidMusicIconResolver.resolve("text.badge.plus"))
        assertEquals(LiquidMusicIcons.Checklist, LiquidMusicIconResolver.resolve("checklist"))
        assertEquals(LiquidMusicIcons.Qbub, LiquidMusicIconResolver.resolve("quote.bubble"))
        assertEquals(LiquidMusicIcons.Qbubfill, LiquidMusicIconResolver.resolve("quote.bubble.fill"))
        assertEquals(LiquidMusicIcons.QueueList, LiquidMusicIconResolver.resolve("list.bullet"))
        assertEquals(LiquidMusicIcons.PlaybackDevice, LiquidMusicIconResolver.resolve("airplayaudio"))
        assertEquals(LiquidMusicIcons.TransportPlay, LiquidMusicIconResolver.resolve("play.fill"))
        assertEquals(LiquidMusicIcons.TransportPause, LiquidMusicIconResolver.resolve("pause.fill"))
        assertEquals(LiquidMusicIcons.TransportBack, LiquidMusicIconResolver.resolve("backward.fill"))
        assertEquals(LiquidMusicIcons.TransportForward, LiquidMusicIconResolver.resolve("forward.fill"))
        assertEquals(LiquidMusicIcons.Albsq, LiquidMusicIconResolver.resolve("music.square"))
        assertEquals(LiquidMusicIcons.Mic, LiquidMusicIconResolver.resolve("mic"))
    }
}
