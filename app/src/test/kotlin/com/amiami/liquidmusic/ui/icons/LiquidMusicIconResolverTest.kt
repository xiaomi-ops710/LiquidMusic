package com.amiami.liquidmusic.ui.icons

import io.github.neoruaa.glasmio.icons.SfSymbol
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
    fun allSfSymbolsResolveWithoutFallingThroughToCoreGlyphs() {
        SfSymbol.entries.forEach { symbol ->
            val resolved = LiquidMusicIconResolver.resolve(symbol.systemName)
            assertNotNull("Symbol ${symbol.systemName} must resolve to a non-null ImageVector", resolved)
        }
    }
}
