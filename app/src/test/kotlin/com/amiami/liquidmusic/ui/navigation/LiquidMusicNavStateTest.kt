package com.amiami.liquidmusic.ui.navigation

import androidx.compose.runtime.saveable.SaverScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiquidMusicNavStateTest {
    @Test
    fun all21RoutesRoundTripThroughRouteKey() {
        val routes = listOf(
            // Top-level (5)
            LiquidMusicRoute.Home,
            LiquidMusicRoute.New,
            LiquidMusicRoute.Radio,
            LiquidMusicRoute.Library,
            LiquidMusicRoute.Search,
            // Library sub-routes (9)
            LiquidMusicRoute.RecentAdded,
            LiquidMusicRoute.PlayHistory,
            LiquidMusicRoute.TopPlayed,
            LiquidMusicRoute.Artists,
            LiquidMusicRoute.Albums,
            LiquidMusicRoute.Songs,
            LiquidMusicRoute.Downloads,
            LiquidMusicRoute.Playlists,
            LiquidMusicRoute.Favorites,
            // Detail routes (7)
            LiquidMusicRoute.PlaylistDetail("pl_abc:1"),
            LiquidMusicRoute.FolderDetail("fo_xyz"),
            LiquidMusicRoute.ItunesAlbumDetail("1234567890"),
            LiquidMusicRoute.ArtistDetail("星野源"),
            LiquidMusicRoute.InternetArchiveDetail("archive:item/2026"),
            LiquidMusicRoute.LocalAlbumDetail("Artist Name|Album: Vol.1"),
            LiquidMusicRoute.LocalArtistDetail("Local: Artist"),
        )
        assertEquals(21, routes.size)
        routes.forEach { route ->
            val encoded = route.routeKey
            val decoded = LiquidMusicRoute.fromRouteKey(encoded)
            assertEquals("Round-trip failed for $encoded", route, decoded)
        }
        assertEquals(LiquidMusicRoute.Home, LiquidMusicRoute.fromRouteKey("unknown:route"))
    }

    @Test
    fun switchingTabsPreservesIndependentBackStacksAndReselectPopsToRoot() {
        var state = LiquidMusicNavState()
        state = state.navigate(LiquidMusicRoute.ItunesAlbumDetail("alb1"))
        assertEquals(TopTab.HOME, state.activeTab)
        assertEquals(
            listOf(LiquidMusicRoute.Home, LiquidMusicRoute.ItunesAlbumDetail("alb1")),
            state.currentStack,
        )

        state = state.selectTab(TopTab.LIBRARY)
        state = state.navigate(LiquidMusicRoute.Playlists)
        state = state.navigate(LiquidMusicRoute.PlaylistDetail("pl1"))
        assertEquals(TopTab.LIBRARY, state.activeTab)
        assertEquals(3, state.currentStack.size)

        // Switching back to HOME retains HOME's detail stack
        state = state.selectTab(TopTab.HOME)
        assertEquals(LiquidMusicRoute.ItunesAlbumDetail("alb1"), state.currentRoute)

        // Reselecting HOME pops HOME back to root
        state = state.selectTab(TopTab.HOME)
        assertEquals(listOf(LiquidMusicRoute.Home), state.currentStack)

        // LIBRARY's stack remained intact
        state = state.selectTab(TopTab.LIBRARY)
        assertEquals(LiquidMusicRoute.PlaylistDetail("pl1"), state.currentRoute)
    }

    @Test
    fun searchStackPreservesUnderlyingTabAndDetailStack() {
        var state = LiquidMusicNavState()
            .selectTab(TopTab.NEW)
            .navigate(LiquidMusicRoute.ItunesAlbumDetail("42"))

        state = state.openSearch()
        assertTrue(state.isSearching)
        assertEquals(listOf(LiquidMusicRoute.Search), state.currentStack)

        state = state.navigate(LiquidMusicRoute.ArtistDetail("Neon Tide"))
        assertEquals(
            listOf(LiquidMusicRoute.Search, LiquidMusicRoute.ArtistDetail("Neon Tide")),
            state.currentStack,
        )

        // Back pops detail within search, then exits search back to NEW's detail stack
        state = state.popBack()
        assertTrue(state.isSearching)
        assertEquals(LiquidMusicRoute.Search, state.currentRoute)

        state = state.popBack()
        assertFalse(state.isSearching)
        assertEquals(TopTab.NEW, state.activeTab)
        assertEquals(LiquidMusicRoute.ItunesAlbumDetail("42"), state.currentRoute)
    }

    @Test
    fun sidebarNavigationSetsRootPlusDestination() {
        val state = LiquidMusicNavState()
            .openSearch()
            .navigate(LiquidMusicRoute.Favorites, fromSidebar = true)

        assertFalse(state.isSearching)
        assertEquals(TopTab.LIBRARY, state.activeTab)
        assertEquals(listOf(LiquidMusicRoute.Library, LiquidMusicRoute.Favorites), state.currentStack)
    }

    @Test
    fun popToPrefixTruncatesOnlyValidProperPrefix() {
        val initial = LiquidMusicNavState()
            .selectTab(TopTab.LIBRARY)
            .navigate(LiquidMusicRoute.Playlists)
            .navigate(LiquidMusicRoute.FolderDetail("f1"))
            .navigate(LiquidMusicRoute.PlaylistDetail("p1"))

        val truncated = initial.popToPrefix(listOf(LiquidMusicRoute.Library, LiquidMusicRoute.Playlists))
        assertEquals(listOf(LiquidMusicRoute.Library, LiquidMusicRoute.Playlists), truncated.currentStack)

        // Invalid prefix is a no-op
        assertEquals(initial, initial.popToPrefix(listOf(LiquidMusicRoute.Home)))
        // Same-length prefix is a no-op
        assertEquals(initial, initial.popToPrefix(initial.currentStack))
    }

    @Test
    fun saverRoundTripsSpecialCharactersAcrossAllStacks() {
        val original = LiquidMusicNavState(
            activeTab = TopTab.LIBRARY,
            tabStacks = mapOf(
                TopTab.HOME to listOf(
                    LiquidMusicRoute.Home,
                    LiquidMusicRoute.ArtistDetail("A:B|C,日本"),
                ),
                TopTab.NEW to listOf(
                    LiquidMusicRoute.New,
                    LiquidMusicRoute.ItunesAlbumDetail("9988"),
                ),
                TopTab.RADIO to listOf(LiquidMusicRoute.Radio),
                TopTab.LIBRARY to listOf(
                    LiquidMusicRoute.Library,
                    LiquidMusicRoute.LocalAlbumDetail("椎名林檎|勝訴:ストリップ"),
                ),
            ),
            searchStack = listOf(
                LiquidMusicRoute.Search,
                LiquidMusicRoute.InternetArchiveDetail("ia:test|01"),
            ),
        )

        val scope = SaverScope { true }
        val saved = with(LiquidMusicNavStateSaver) { scope.save(original) }!!
        val restored = LiquidMusicNavStateSaver.restore(saved)
        assertEquals(original, restored)
    }
}
