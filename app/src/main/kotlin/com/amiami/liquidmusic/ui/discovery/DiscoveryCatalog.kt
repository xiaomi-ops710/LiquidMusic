package com.amiami.liquidmusic.ui.discovery

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.amiami.liquidmusic.domain.model.SearchSource
import com.amiami.liquidmusic.ui.icons.Heroicons
import dev.liquiddroid.compose.GlassSymbol
import dev.liquiddroid.compose.LiquidIcon
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors

@Immutable
data class DiscoveryGenre(
    val name: String,
    val query: String,
    val baseHue: Float,
) {
    fun cardGradient(hueOffset: Float = 0f): List<Color> {
        val h = (baseHue + hueOffset) % 360f
        return listOf(
            Color.hsl(h, 0.74f, 0.50f),
            Color.hsl((h + 26f) % 360f, 0.78f, 0.34f),
        )
    }
}

enum class RadioLogoKind {
    ONE,
    HITS,
    COUNTRY,
    MUSICA_UNO,
    CLUB,
    CHILL,
}

@Immutable
data class RadioLogoTileSpec(
    val id: String,
    val kind: RadioLogoKind,
    val title: String,
    val queryTerm: String,
    val accentColor: Color,
    val cardBgColor: Color,
    val darkCard: Boolean,
)

@Immutable
data class RadioOnAirShowSpec(
    val id: String,
    val kind: RadioLogoKind?,
    val artMark: String,
    val scheduleLabel: String,
    val title: String,
    val description: String,
    val queryTerm: String,
    val accentColor: Color,
    val stageTopColors: List<Color>,
    val footerColor: Color,
    val lightStage: Boolean,
)

/**
 * Pure discovery catalog constants mirroring `CATS`, `RSTA`, `RLIVE`, and the 6 online search
 * sources from `legacy-web/app.js` with neutral branding for public distribution.
 */
object DiscoveryCatalog {
    val genres: List<DiscoveryGenre> = listOf(
        "Pop" to "pop",
        "Hits" to "hits",
        "J-POP" to "j-pop",
        "Alternative" to "alternative",
        "Hip-Hop" to "hip hop",
        "Country" to "country",
        "Dance" to "dance",
        "Rock" to "rock",
        "Latin" to "latin",
        "R&B" to "r&b",
        "Jazz" to "jazz",
        "Classical" to "classical",
        "Electronic" to "electronic",
        "Anime" to "anime",
        "Soul / Funk" to "soul funk",
        "Reggae" to "reggae",
        "Blues" to "blues",
        "Lo-fi" to "lofi",
    ).mapIndexed { idx, (name, query) ->
        DiscoveryGenre(
            name = name,
            query = query,
            baseHue = ((idx * 47 + 340) % 360).toFloat(),
        )
    }

    val radioLogoTiles: List<RadioLogoTileSpec> = listOf(
        RadioLogoTileSpec(
            id = "rt1",
            kind = RadioLogoKind.ONE,
            title = "Station 1",
            queryTerm = "pop hits",
            accentColor = Color(0xFFFA2D48),
            cardBgColor = Color(0xFFF6F6F8),
            darkCard = false,
        ),
        RadioLogoTileSpec(
            id = "rthits",
            kind = RadioLogoKind.HITS,
            title = "Hits Radio",
            queryTerm = "top hits",
            accentColor = Color(0xFF0A84FF),
            cardBgColor = Color(0xFFF6F6F8),
            darkCard = false,
        ),
        RadioLogoTileSpec(
            id = "rtctry",
            kind = RadioLogoKind.COUNTRY,
            title = "Country Radio",
            queryTerm = "country",
            accentColor = Color(0xFFF5A623),
            cardBgColor = Color(0xFFF6F6F8),
            darkCard = false,
        ),
        RadioLogoTileSpec(
            id = "rtuno",
            kind = RadioLogoKind.MUSICA_UNO,
            title = "Música Uno",
            queryTerm = "latin pop",
            accentColor = Color(0xFFD9387A),
            cardBgColor = Color(0xFF9C9DA3),
            darkCard = true,
        ),
        RadioLogoTileSpec(
            id = "rtclub",
            kind = RadioLogoKind.CLUB,
            title = "Club Radio",
            queryTerm = "dance club",
            accentColor = Color(0xFF55555B),
            cardBgColor = Color(0xFFA0A0A6),
            darkCard = true,
        ),
        RadioLogoTileSpec(
            id = "rtchill",
            kind = RadioLogoKind.CHILL,
            title = "Chill Radio",
            queryTerm = "chill lofi",
            accentColor = Color(0xFF2E90FF),
            cardBgColor = Color(0xFFF6F6F8),
            darkCard = false,
        ),
    )

    val radioOnAirShows: List<RadioOnAirShowSpec> = listOf(
        RadioOnAirShowSpec(
            id = "live_1",
            kind = RadioLogoKind.ONE,
            artMark = "1",
            scheduleLabel = "LIVE · 毎日放送",
            title = "Music Radio 1",
            description = "今日の新曲・ワールドワイドのトップヒットをノンストップでお届け。",
            queryTerm = "pop hits",
            accentColor = Color(0xFFFA2D48),
            stageTopColors = listOf(Color(0xFFF7F7FA), Color(0xFFEBEBF0)),
            footerColor = Color(0xFF8B8484),
            lightStage = true,
        ),
        RadioOnAirShowSpec(
            id = "live_hits",
            kind = RadioLogoKind.HITS,
            artMark = "HITS",
            scheduleLabel = "LIVE · ヒット選曲",
            title = "Music Hits",
            description = "時代を象徴する定番ポップ＆名曲ミックスを一日中オンエア。",
            queryTerm = "top hits",
            accentColor = Color(0xFF0A84FF),
            stageTopColors = listOf(Color(0xFFF4F8FF), Color(0xFFE4EEFF)),
            footerColor = Color(0xFF5F7891),
            lightStage = true,
        ),
        RadioOnAirShowSpec(
            id = "live_chill",
            kind = RadioLogoKind.CHILL,
            artMark = "Chill",
            scheduleLabel = "LIVE · チル",
            title = "Music Chill",
            description = "夜や作業に寄り添うメロウなローファイ＆アンビエント選曲。",
            queryTerm = "chill lofi",
            accentColor = Color(0xFF2E90FF),
            stageTopColors = listOf(Color(0xFF24344D), Color(0xFF142136)),
            footerColor = Color(0xFF2D3F59),
            lightStage = false,
        ),
        RadioOnAirShowSpec(
            id = "live_anime",
            kind = null,
            artMark = "ANIME",
            scheduleLabel = "LIVE · アニソン",
            title = "Anime Radio",
            description = "話題のアニメ主題歌＆サウンドトラック特集ステーション。",
            queryTerm = "anime",
            accentColor = Color(0xFFFF375F),
            stageTopColors = listOf(Color(0xFFC43A9E), Color(0xFFFA2D48)),
            footerColor = Color(0xFF7B2B5C),
            lightStage = false,
        ),
    )

    val onlineSearchSources: List<Pair<SearchSource, String>> = listOf(
        SearchSource.YOUTUBE to "YouTube",
        SearchSource.AUDIUS to "Audius",
        SearchSource.INTERNET_ARCHIVE to "Internet Archive",
        SearchSource.WIKIMEDIA_COMMONS to "Wikimedia",
        SearchSource.JAMENDO to "Jamendo",
        SearchSource.ITUNES to "iTunes(30秒)",
    )

    fun resolveOnlineSource(source: SearchSource): SearchSource =
        if (source == SearchSource.LIBRARY) SearchSource.AUDIUS else source

    fun shouldDebounceSearch(query: String, source: SearchSource): Boolean =
        query.trim().isNotEmpty() || source == SearchSource.LIBRARY
}

@Composable
internal fun DiscoveryLargeTitle(
    title: String,
    collapseProgress: () -> Float,
    modifier: Modifier = Modifier,
) {
    val colors = LocalGlassColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .graphicsLayer {
                val p = collapseProgress().coerceIn(0f, 1f)
                alpha = 1f - p
                val scale = 1f - 0.04f * p
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(0f, 0.5f)
            }
            .padding(top = 2.dp, bottom = 4.dp),
    ) {
        Text(
            text = title,
            style = IosTypography.largeTitle.copy(fontWeight = FontWeight.Bold),
            color = colors.content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun DiscoverySectionHeader(
    title: String,
    onClick: (() -> Unit)? = null,
    trailingActionLabel: String? = null,
    onTrailingAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = LocalGlassColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .then(
                if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier,
            )
            .padding(top = 10.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                ),
                color = colors.content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (onClick != null) {
                LiquidIcon(
                    symbol = GlassSymbol.Vector(Heroicons.Outline.ChevronRight),
                    contentDescription = null,
                    size = 16.dp,
                    tint = colors.secondaryContent,
                )
            }
        }
        if (trailingActionLabel != null && onTrailingAction != null) {
            Text(
                text = trailingActionLabel,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clickable(role = Role.Button, onClick = onTrailingAction)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
            )
        }
    }
}
