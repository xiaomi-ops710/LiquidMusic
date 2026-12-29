package com.amiami.liquidmusic.ui.components

import com.amiami.liquidmusic.domain.model.Album
import com.amiami.liquidmusic.domain.model.AudioSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtworkUrlResolverTest {
    @Test
    fun upgradesYouTubeUrlsPerTierAndRetainsOriginalFallback() {
        val raw = "https://i.ytimg.com/vi/dQw4w9WgXcQ/mqdefault.jpg"
        val full = ArtworkUrlResolver.candidateUrls(raw, ArtworkSizeTier.FULL)
        assertEquals(
            listOf(
                "https://i.ytimg.com/vi/dQw4w9WgXcQ/maxresdefault.jpg",
                "https://i.ytimg.com/vi/dQw4w9WgXcQ/hq720.jpg",
                "https://i.ytimg.com/vi/dQw4w9WgXcQ/sddefault.jpg",
                "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg",
                raw,
            ),
            full,
        )

        val card = ArtworkUrlResolver.candidateUrls(raw, ArtworkSizeTier.CARD)
        assertEquals("https://i.ytimg.com/vi/dQw4w9WgXcQ/hq720.jpg", card.first())
        assertTrue(card.contains(raw))

        val thumb = ArtworkUrlResolver.candidateUrls(raw, ArtworkSizeTier.THUMBNAIL)
        assertEquals(raw, thumb.first())
    }

    @Test
    fun detectsYouTubeTinyPlaceholderAndLetterboxVariants() {
        val raw = "https://i.ytimg.com/vi/abc123/mqdefault.jpg"
        val maxres = "https://i.ytimg.com/vi/abc123/maxresdefault.jpg"
        val sd = "https://i.ytimg.com/vi/abc123/sddefault.jpg"
        val hq = "https://i.ytimg.com/vi/abc123/hqdefault.jpg"

        assertTrue(ArtworkUrlResolver.isYouTubeTinyPlaceholder(120, 90, maxres, raw))
        assertFalse(ArtworkUrlResolver.isYouTubeTinyPlaceholder(1280, 720, maxres, raw))
        assertFalse(ArtworkUrlResolver.isYouTubeTinyPlaceholder(120, 90, raw, raw))

        assertTrue(ArtworkUrlResolver.isYouTubeLetterboxedVariant(sd))
        assertTrue(ArtworkUrlResolver.isYouTubeLetterboxedVariant(hq))
        assertFalse(ArtworkUrlResolver.isYouTubeLetterboxedVariant(maxres))
    }

    @Test
    fun upgradesItunesAndAudiusAndGoogleArtworkPerTier() {
        val itunes = "https://is1-ssl.mzstatic.com/image/thumb/Music/600x600bb.jpg"
        val itunesFull = ArtworkUrlResolver.candidateUrls(itunes, ArtworkSizeTier.FULL)
        assertEquals("https://is1-ssl.mzstatic.com/image/thumb/Music/1200x1200bb.jpg", itunesFull.first())

        val audius = "https://creatornode.audius.co/content/abc/480x480.jpg"
        val audiusFull = ArtworkUrlResolver.candidateUrls(audius, ArtworkSizeTier.FULL)
        assertEquals("https://creatornode.audius.co/content/abc/1000x1000.jpg", audiusFull.first())

        val lh3 = "https://lh3.googleusercontent.com/xyz=w226-h226-l90-rj"
        val lh3Full = ArtworkUrlResolver.candidateUrls(lh3, ArtworkSizeTier.FULL)
        assertEquals("https://lh3.googleusercontent.com/xyz=w1200-h1200-l90-rj", lh3Full.first())
    }

    @Test
    fun albumResolvedCollectionIdStripsIalbumPrefix() {
        val withPrefix = Album(
            id = "ialbum:1440857781",
            title = "Test",
            artist = "Artist",
            source = AudioSource.ITUNES,
            collectionId = "1440857781",
        )
        val missingCollectionId = Album(
            id = "ialbum:99887766",
            title = "Test",
            artist = "Artist",
            source = AudioSource.ITUNES,
            collectionId = null,
        )
        val prefixedCollectionId = Album(
            id = "ialbum:554433",
            title = "Test",
            artist = "Artist",
            source = AudioSource.ITUNES,
            collectionId = "ialbum:554433",
        )
        assertEquals("1440857781", withPrefix.resolvedCollectionId)
        assertEquals("99887766", missingCollectionId.resolvedCollectionId)
        assertEquals("554433", prefixedCollectionId.resolvedCollectionId)
    }
}
