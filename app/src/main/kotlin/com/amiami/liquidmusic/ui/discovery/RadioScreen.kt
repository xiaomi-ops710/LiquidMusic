package com.amiami.liquidmusic.ui.discovery

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amiami.liquidmusic.ui.icons.LiquidMusicIcons
import dev.liquiddroid.compose.GlassSymbol
import dev.liquiddroid.compose.LiquidIcon
import io.github.neoruaa.glasmio.scaffold.GlasmioProgressIndicator
import io.github.neoruaa.glasmio.scaffold.rememberGlasmioFlingBehavior
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Phase 4 Radio Screen modeled after Apple Music's Radio layout:
 * - Top 3x2 branded station logo tile grid (1 / HITS / COUNTRY / MÚSICA UNO / club / Chill)
 * - "ライブ配信のラジオを聴こう" split on-air hero carousel (4 live station cards)
 * - 18 genre stations grid backed by live `RadioRepository.buildStation(...)`.
 */
@Composable
fun RadioScreen(
    listState: LazyListState,
    contentPadding: PaddingValues,
    collapseProgress: () -> Float,
    onPlayStation: (term: String, displayLabel: String) -> Unit,
    modifier: Modifier = Modifier,
    loadingStationTerm: String? = null,
) {
    val stationTileRows = remember { DiscoveryCatalog.radioLogoTiles.chunked(3) }
    val genreRows = remember { DiscoveryCatalog.genres.chunked(2) }

    LazyColumn(
        state = listState,
        flingBehavior = rememberGlasmioFlingBehavior(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding(),
            bottom = contentPadding.calculateBottomPadding(),
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxSize(),
    ) {
        item(key = "radio_title", contentType = "title") {
            DiscoveryLargeTitle(title = "ラジオ", collapseProgress = collapseProgress)
        }

        // 3x2 Apple Music-style square station tiles
        itemsIndexed(
            stationTileRows,
            key = { idx, _ -> "radio_logo_row_$idx" },
            contentType = { _, _ -> "logo_row" },
        ) { _, rowTiles ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                rowTiles.forEach { spec ->
                    RadioLogoTile(
                        spec = spec,
                        isLoading = spec.queryTerm == loadingStationTerm,
                        onClick = { onPlayStation(spec.queryTerm, spec.title) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        item(key = "radio_on_air_header", contentType = "header") {
            DiscoverySectionHeader(title = "ライブ配信のラジオを聴こう")
        }

        // Edge-to-edge split on-air cards matching Apple Music screenshot
        item(key = "radio_on_air_row", contentType = "on_air_row") {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(
                    DiscoveryCatalog.radioOnAirShows,
                    key = { it.id },
                    contentType = { "on_air_card" },
                ) { show ->
                    RadioOnAirCard(
                        show = show,
                        isLoading = show.queryTerm == loadingStationTerm,
                        onClick = { onPlayStation(show.queryTerm, show.title) },
                    )
                }
            }
        }

        item(key = "radio_genres_header", contentType = "header") {
            DiscoverySectionHeader(title = "ジャンル別ステーション")
        }

        itemsIndexed(
            genreRows,
            key = { idx, _ -> "radio_genre_row_$idx" },
            contentType = { _, _ -> "genre_row" },
        ) { _, pair ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                pair.forEach { genre ->
                    val genreBrush = remember(genre.query) {
                        Brush.linearGradient(genre.cardGradient(hueOffset = 220f))
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(86.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(genreBrush)
                            .clickable(role = Role.Button) {
                                onPlayStation(genre.query, "${genre.name} ステーション")
                            }
                            .padding(14.dp),
                    ) {
                        if (genre.query == loadingStationTerm) {
                            GlasmioProgressIndicator(
                                color = Color.White,
                                modifier = Modifier
                                    .size(20.dp)
                                    .align(Alignment.TopEnd),
                            )
                        } else {
                            LiquidIcon(
                                symbol = GlassSymbol.Vector(LiquidMusicIcons.Ptradio),
                                contentDescription = null,
                                size = 22.dp,
                                tint = Color.White.copy(alpha = 0.78f),
                                modifier = Modifier.align(Alignment.TopEnd),
                            )
                        }
                        Text(
                            text = "${genre.name} ステーション",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.align(Alignment.BottomStart),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RadioLogoTile(
    spec: RadioLogoTileSpec,
    isLoading: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val captionTextColor = if (spec.darkCard) Color(0xFF2C2C30) else Color(0xFF222226)
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(18.dp))
            .background(spec.cardBgColor)
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                RadioBrandMark(kind = spec.kind, large = false)
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                LiquidIcon(
                    symbol = GlassSymbol.Vector(LiquidMusicIcons.Note1),
                    contentDescription = null,
                    size = 10.dp,
                    tint = captionTextColor,
                )
                Spacer(Modifier.width(2.dp))
                Text(
                    text = "music ",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                    ),
                    color = captionTextColor,
                    maxLines = 1,
                )
                Text(
                    text = "radio",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                    ),
                    color = spec.accentColor,
                    maxLines = 1,
                )
            }
        }
        if (isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.36f)),
                contentAlignment = Alignment.Center,
            ) {
                GlasmioProgressIndicator(color = Color.White, modifier = Modifier.size(22.dp))
            }
        }
    }
}

@Composable
private fun RadioOnAirCard(
    show: RadioOnAirShowSpec,
    isLoading: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val stageBrush = remember(show.id) { Brush.linearGradient(show.stageTopColors) }
    Box(
        modifier = modifier
            .width(274.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
        // Upper visual stage
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(176.dp)
                .background(stageBrush)
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Spacer(Modifier.height(4.dp))
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                if (show.kind != null) {
                    RadioBrandMark(kind = show.kind, large = true)
                } else {
                    Text(
                        text = show.artMark,
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontWeight = FontWeight.Black,
                            letterSpacing = 2.sp,
                        ),
                        color = Color.White,
                    )
                }
            }
            val subColor = if (show.lightStage) Color(0xFF222226) else Color.White.copy(alpha = 0.90f)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                LiquidIcon(
                    symbol = GlassSymbol.Vector(LiquidMusicIcons.Note1),
                    contentDescription = null,
                    size = 13.dp,
                    tint = subColor,
                )
                Spacer(Modifier.width(3.dp))
                Text(
                    text = "music ",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = subColor,
                )
                Text(
                    text = "radio",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (show.lightStage) show.accentColor else Color.White,
                )
            }
        }

        // Lower tinted info footer matching Apple Music screenshot
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(show.footerColor)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = show.scheduleLabel,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White.copy(alpha = 0.80f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = show.title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = show.description,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.86f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        }
        if (isLoading) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(Color.Black.copy(alpha = 0.36f)),
                contentAlignment = Alignment.Center,
            ) {
                GlasmioProgressIndicator(color = Color.White, modifier = Modifier.size(28.dp))
            }
        }
    }
}

@Composable
private fun RadioBrandMark(
    kind: RadioLogoKind,
    large: Boolean,
) {
    when (kind) {
        RadioLogoKind.ONE -> {
            Text(
                text = "1",
                fontSize = if (large) 86.sp else 54.sp,
                fontWeight = FontWeight.Black,
                color = Color(0xFFE6313E),
                lineHeight = if (large) 88.sp else 56.sp,
            )
        }

        RadioLogoKind.HITS -> {
            val size = if (large) 30.sp else 18.sp
            val lh = if (large) 28.sp else 17.sp
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "HITS",
                    fontSize = size,
                    lineHeight = lh,
                    fontWeight = FontWeight.Black,
                    fontStyle = FontStyle.Italic,
                    color = Color(0xFF1E56F0),
                )
                Text(
                    text = "HITS",
                    fontSize = size,
                    lineHeight = lh,
                    fontWeight = FontWeight.Black,
                    fontStyle = FontStyle.Italic,
                    color = Color(0xFF288CFF),
                )
                Text(
                    text = "HITS",
                    fontSize = size,
                    lineHeight = lh,
                    fontWeight = FontWeight.Black,
                    fontStyle = FontStyle.Italic,
                    color = Color(0xFF42C7FF),
                )
            }
        }

        RadioLogoKind.COUNTRY -> {
            Box(contentAlignment = Alignment.Center) {
                FivePointStar(
                    color = Color(0xFFF5B433),
                    size = if (large) 76.dp else 54.dp,
                )
                Text(
                    text = "COUNTRY",
                    fontSize = if (large) 22.sp else 14.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-0.5).sp,
                    color = Color(0xFF1F47B8),
                    maxLines = 1,
                )
            }
        }

        RadioLogoKind.MUSICA_UNO -> {
            Text(
                text = "MÚSICA\nUNO",
                fontSize = if (large) 28.sp else 16.sp,
                lineHeight = if (large) 29.sp else 17.sp,
                fontWeight = FontWeight.Black,
                fontStyle = FontStyle.Italic,
                color = Color(0xFF8C467B),
                textAlign = TextAlign.Center,
            )
        }

        RadioLogoKind.CLUB -> {
            Text(
                text = "club",
                fontSize = if (large) 44.sp else 27.sp,
                fontWeight = FontWeight.Black,
                fontStyle = FontStyle.Italic,
                color = Color(0xFF4D4D54),
                letterSpacing = (-1).sp,
            )
        }

        RadioLogoKind.CHILL -> {
            Text(
                text = "Chill",
                fontSize = if (large) 46.sp else 28.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color(0xFF4C8EFF),
                letterSpacing = (-0.5).sp,
            )
        }
    }
}

@Composable
private fun FivePointStar(
    color: Color,
    size: Dp,
) {
    val starPath = remember { Path() }
    Canvas(modifier = Modifier.size(size)) {
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val outerR = this.size.minDimension / 2f
        val innerR = outerR * 0.42f
        starPath.reset()
        for (i in 0 until 10) {
            val r = if (i % 2 == 0) outerR else innerR
            val angle = -PI / 2.0 + i * PI / 5.0
            val x = cx + (r * cos(angle)).toFloat()
            val y = cy + (r * sin(angle)).toFloat()
            if (i == 0) starPath.moveTo(x, y) else starPath.lineTo(x, y)
        }
        starPath.close()
        drawPath(starPath, color = color)
    }
}
