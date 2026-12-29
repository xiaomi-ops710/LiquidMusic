package com.amiami.liquidmusic.ui.discovery

import com.amiami.liquidmusic.domain.model.SearchSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscoveryCatalogTest {
    @Test
    fun definesAll18Genres6RadioLogoTiles4OnAirShowsAnd6OnlineSources() {
        assertEquals(18, DiscoveryCatalog.genres.size)
        assertEquals(18, DiscoveryCatalog.genres.map { it.name }.distinct().size)
        assertTrue(DiscoveryCatalog.genres.all { it.query.isNotBlank() })

        assertEquals(6, DiscoveryCatalog.radioLogoTiles.size)
        assertEquals(6, DiscoveryCatalog.radioLogoTiles.map { it.kind }.distinct().size)
        assertTrue(DiscoveryCatalog.radioLogoTiles.all { it.queryTerm.isNotBlank() })

        assertEquals(4, DiscoveryCatalog.radioOnAirShows.size)
        assertTrue(DiscoveryCatalog.radioOnAirShows.all { it.queryTerm.isNotBlank() && it.title.isNotBlank() })

        assertEquals(6, DiscoveryCatalog.onlineSearchSources.size)
        assertFalse(DiscoveryCatalog.onlineSearchSources.any { it.first == SearchSource.LIBRARY })
    }

    @Test
    fun searchSourceHelpersResolveOnlineFallbackAndDebouncePolicy() {
        assertEquals(SearchSource.AUDIUS, DiscoveryCatalog.resolveOnlineSource(SearchSource.LIBRARY))
        assertEquals(SearchSource.YOUTUBE, DiscoveryCatalog.resolveOnlineSource(SearchSource.YOUTUBE))
        assertEquals(SearchSource.JAMENDO, DiscoveryCatalog.resolveOnlineSource(SearchSource.JAMENDO))

        assertFalse(DiscoveryCatalog.shouldDebounceSearch("   ", SearchSource.YOUTUBE))
        assertTrue(DiscoveryCatalog.shouldDebounceSearch("music", SearchSource.YOUTUBE))
        assertTrue(DiscoveryCatalog.shouldDebounceSearch("", SearchSource.LIBRARY))

        // Confirm-only trigger policy
        assertFalse(SearchTriggerPolicy.shouldExecuteSearch("", SearchSource.YOUTUBE, ""))
        assertFalse(SearchTriggerPolicy.shouldExecuteSearch("   ", SearchSource.LIBRARY, ""))
        assertTrue(SearchTriggerPolicy.shouldExecuteSearch("yoasobi", SearchSource.YOUTUBE, ""))
        assertFalse(SearchTriggerPolicy.shouldExecuteSearch("chill", SearchSource.JAMENDO, ""))
        assertTrue(SearchTriggerPolicy.shouldExecuteSearch("chill", SearchSource.JAMENDO, "demo_key"))
        // Japanese IME active composition must never trigger hardware Enter search
        assertFalse(SearchTriggerPolicy.shouldTriggerHardwareEnter(hasActiveImeComposition = true))
        assertTrue(SearchTriggerPolicy.shouldTriggerHardwareEnter(hasActiveImeComposition = false))
    }
}
