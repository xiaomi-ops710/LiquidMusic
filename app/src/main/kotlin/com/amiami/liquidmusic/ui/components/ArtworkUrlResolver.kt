package com.amiami.liquidmusic.ui.components

/**
 * Resolution tiers for artwork fetching and memory caching.
 * Keeping distinct tiers ensures list thumbnails never evict or get stretched inside Now Playing.
 */
enum class ArtworkSizeTier(val maxDimensionPx: Int) {
    THUMBNAIL(320),
    CARD(640),
    FULL(1200),
}

/**
 * Pure Kotlin artwork URL upgrader & YouTube placeholder/letterbox detector.
 */
object ArtworkUrlResolver {
    private val YT_IMG_REGEX = Regex(
        "^(https?://(?:i|img)\\.(?:ytimg|youtube)\\.com/vi(?:_webp)?/[^/]+/)([^/?#]+)(\\.jpg|\\.webp)(\\?.*)?$",
        RegexOption.IGNORE_CASE,
    )
    private val GOOGLE_SIZE_REGEX = Regex("=([ws])\\d+(-h\\d+)?[^/?#]*$")
    private val MZSTATIC_SIZE_REGEX = Regex("/\\d+x\\d+(bb)?\\.(jpg|png|webp)", RegexOption.IGNORE_CASE)
    private val AUDIUS_SIZE_REGEX = Regex("^(.*)/(150x150|480x480|1000x1000)(\\.[a-zA-Z]+)(\\?.*)?$")

    fun candidateUrls(rawUrl: String, tier: ArtworkSizeTier): List<String> {
        val clean = rawUrl.trim()
        if (clean.isEmpty()) return emptyList()

        // 1. YouTube video thumbnails
        YT_IMG_REGEX.matchEntire(clean)?.let { match ->
            val prefix = match.groupValues[1]
            val ext = match.groupValues[3]
            val query = match.groupValues[4]
            val variants = when (tier) {
                ArtworkSizeTier.FULL -> listOf("maxresdefault", "hq720", "sddefault", "hqdefault")
                ArtworkSizeTier.CARD -> listOf("hq720", "sddefault", "hqdefault")
                ArtworkSizeTier.THUMBNAIL -> listOf("mqdefault", "hqdefault")
            }
            return (variants.map { "$prefix$it$ext$query" } + clean).distinct()
        }

        // 2. Google / YouTube Music thumbnails (`lh3.googleusercontent.com` / `yt3.ggpht.com`)
        if (clean.contains("googleusercontent.com", ignoreCase = true) ||
            clean.contains("ggpht.com", ignoreCase = true)
        ) {
            val replacement = when (tier) {
                ArtworkSizeTier.FULL -> "=w1200-h1200-l90-rj"
                ArtworkSizeTier.CARD -> "=w544-h544-l90-rj"
                ArtworkSizeTier.THUMBNAIL -> "=w226-h226-l90-rj"
            }
            if (GOOGLE_SIZE_REGEX.containsMatchIn(clean)) {
                val upgraded = GOOGLE_SIZE_REGEX.replace(clean, replacement)
                return listOf(upgraded, clean).distinct()
            }
        }

        // 3. Apple / iTunes (`mzstatic.com`)
        if (clean.contains("mzstatic.com", ignoreCase = true) && MZSTATIC_SIZE_REGEX.containsMatchIn(clean)) {
            val sizes = when (tier) {
                ArtworkSizeTier.FULL -> listOf("1200x1200", "600x600")
                ArtworkSizeTier.CARD -> listOf("600x600")
                ArtworkSizeTier.THUMBNAIL -> listOf("300x300")
            }
            val upgraded = sizes.map { size ->
                MZSTATIC_SIZE_REGEX.replace(clean) { m -> "/${size}${m.groupValues[1]}.${m.groupValues[2]}" }
            }
            return (upgraded + clean).distinct()
        }

        // 4. Audius artwork
        AUDIUS_SIZE_REGEX.matchEntire(clean)?.let { match ->
            val base = match.groupValues[1]
            val ext = match.groupValues[3]
            val query = match.groupValues[4]
            val sizes = when (tier) {
                ArtworkSizeTier.FULL -> listOf("1000x1000", "480x480")
                ArtworkSizeTier.CARD -> listOf("480x480", "1000x1000")
                ArtworkSizeTier.THUMBNAIL -> listOf("480x480", "150x150")
            }
            return (sizes.map { "$base/$it$ext$query" } + clean).distinct()
        }

        return listOf(clean)
    }

    /**
     * `sddefault.jpg` (640x480) and `hqdefault.jpg` (480x360) are 4:3 frames with 12.5% black
     * letterbox bars on the top and bottom around a 16:9 image.
     */
    fun isYouTubeLetterboxedVariant(url: String): Boolean {
        val lower = url.lowercase()
        val isYt = lower.contains("ytimg.com") || lower.contains("youtube.com")
        return isYt && (lower.contains("/sddefault.") || lower.contains("/hqdefault."))
    }

    /**
     * YouTube returns HTTP 200 with a 120x90 gray placeholder when an upgraded thumbnail variant
     * (like `maxresdefault.jpg` or `hq720.jpg`) does not exist for a video.
     */
    fun isYouTubeTinyPlaceholder(
        width: Int,
        height: Int,
        candidateUrl: String,
        originalUrl: String,
    ): Boolean {
        if (candidateUrl == originalUrl) return false
        val lower = candidateUrl.lowercase()
        val isYt = lower.contains("ytimg.com") || lower.contains("youtube.com")
        return isYt && width in 1..120 && height in 1..90
    }
}
