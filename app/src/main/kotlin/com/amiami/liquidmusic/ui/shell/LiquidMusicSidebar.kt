package com.amiami.liquidmusic.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.amiami.liquidmusic.domain.model.PinItem
import com.amiami.liquidmusic.domain.model.Playlist
import com.amiami.liquidmusic.ui.icons.Heroicons
import com.amiami.liquidmusic.ui.icons.LiquidMusicIcons
import com.amiami.liquidmusic.ui.navigation.LiquidMusicRoute
import com.amiami.liquidmusic.ui.theme.parseAccentColor
import dev.liquiddroid.compose.GlassSymbol
import dev.liquiddroid.compose.LiquidIcon
import dev.liquiddroid.compose.LiquidIconButton
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.icons.SfSymbol
import io.github.neoruaa.glasmio.ui.GlasmioSidebarRow
import io.github.neoruaa.glasmio.ui.GlasmioSidebarSectionHeader
import io.github.neoruaa.glasmio.ui.GlasmioSidebarToolbar

private data class SidebarNavItem(
    val route: LiquidMusicRoute,
    val label: String,
    val symbol: SfSymbol,
)

private val PrimarySidebarItems = listOf(
    SidebarNavItem(LiquidMusicRoute.Search, "検索", SfSymbol.Search),
    SidebarNavItem(LiquidMusicRoute.Home, "ホーム", SfSymbol.House),
    SidebarNavItem(LiquidMusicRoute.New, "新着", SfSymbol.Safari),
    SidebarNavItem(LiquidMusicRoute.Radio, "ラジオ", SfSymbol.RadioWaves),
)

private val LibrarySidebarItems = listOf(
    SidebarNavItem(LiquidMusicRoute.RecentAdded, "最近追加した項目", SfSymbol.Clock),
    SidebarNavItem(LiquidMusicRoute.PlayHistory, "最近再生した項目", SfSymbol.Clock),
    SidebarNavItem(LiquidMusicRoute.TopPlayed, "よく再生した項目", SfSymbol.Sparkles),
    SidebarNavItem(LiquidMusicRoute.Artists, "アーティスト", SfSymbol.Microphone),
    SidebarNavItem(LiquidMusicRoute.Albums, "アルバム", SfSymbol.SquareStack),
    SidebarNavItem(LiquidMusicRoute.Songs, "曲", SfSymbol.MusicNote),
    SidebarNavItem(LiquidMusicRoute.Downloads, "ダウンロード済み", SfSymbol.Download),
)

/**
 * Tablet / wide-screen sidebar hosted inside `GlasmioAdaptiveNavigationScaffold`.
 * Uses `LiquidMusicIcons.Tabbar` (never CoreGlyphs-derived `GlasmioSidebarToggleIcon`).
 */
@Composable
fun LiquidMusicSidebar(
    currentRoute: LiquidMusicRoute,
    userName: String,
    profileAvatarColorHex: String,
    collapsedSections: Map<String, Boolean>,
    pins: List<PinItem>,
    playlists: List<Playlist>,
    onNavigate: (LiquidMusicRoute) -> Unit,
    onToggleSection: (String, Boolean) -> Unit,
    onRemovePin: (String) -> Unit,
    onSwitchToTabs: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalGlassColors.current
    var editMode by rememberSaveable { mutableStateOf(false) }

    val libExpanded = collapsedSections["lib"] != true
    val pinsExpanded = collapsedSections["pins"] != true
    val plsExpanded = collapsedSections["pls"] != true
    val rootPlaylists = playlists.filter { it.parentFolderId == null }

    Column(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical))
            .padding(horizontal = 10.dp),
    ) {
        GlasmioSidebarToolbar(
            leading = {
                Text(
                    text = if (editMode) "完了" else "編集",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(role = Role.Button) { editMode = !editMode }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
            },
            trailing = {
                LiquidIconButton(
                    symbol = GlassSymbol.Vector(LiquidMusicIcons.Tabbar),
                    contentDescription = "タブバーに切り替え",
                    size = 40.dp,
                    iconSize = 20.dp,
                    onClick = onSwitchToTabs,
                )
            },
        )

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            items(PrimarySidebarItems, key = { "nav_${it.route.routeKey}" }) { item ->
                GlasmioSidebarRow(
                    title = item.label,
                    symbol = item.symbol,
                    selected = currentRoute == item.route,
                    onClick = { onNavigate(item.route) },
                )
            }

            item(key = "section_lib") {
                GlasmioSidebarSectionHeader(
                    title = "ライブラリ",
                    expanded = libExpanded,
                    onExpandedChange = { expanded -> onToggleSection("lib", !expanded) },
                )
            }

            if (libExpanded) {
                item(key = "section_pins") {
                    GlasmioSidebarSectionHeader(
                        title = "ピン",
                        expanded = pinsExpanded,
                        onExpandedChange = { expanded -> onToggleSection("pins", !expanded) },
                        detail = if (pins.isNotEmpty()) pins.size.toString() else null,
                    )
                }

                if (pinsExpanded) {
                    if (pins.isEmpty()) {
                        item(key = "pins_empty") {
                            Text(
                                text = "ピン留めされた項目はありません",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.secondaryContent,
                                modifier = Modifier.padding(start = 16.dp, end = 12.dp, bottom = 6.dp),
                            )
                        }
                    } else {
                        items(pins, key = { "pin_${it.route}" }) { pin ->
                            val targetRoute = LiquidMusicRoute.fromRouteKey(pin.route)
                            GlasmioSidebarRow(
                                title = pin.name,
                                selected = !editMode && currentRoute == targetRoute,
                                onClick = {
                                    if (editMode) onRemovePin(pin.route) else onNavigate(targetRoute)
                                },
                                leading = {
                                    if (editMode) {
                                        Box(
                                            modifier = Modifier
                                                .size(20.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFFFF453A)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            LiquidIcon(
                                                symbol = GlassSymbol.Close,
                                                contentDescription = "ピンを外す",
                                                size = 11.dp,
                                                tint = Color.White,
                                            )
                                        }
                                    } else {
                                        LiquidIcon(
                                            symbol = GlassSymbol.Vector(LiquidMusicIcons.Pin),
                                            contentDescription = null,
                                            size = 18.dp,
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                },
                            )
                        }
                    }
                }

                items(LibrarySidebarItems, key = { "lib_${it.route.routeKey}" }) { item ->
                    GlasmioSidebarRow(
                        title = item.label,
                        symbol = item.symbol,
                        selected = currentRoute == item.route,
                        onClick = { onNavigate(item.route) },
                    )
                }
            }

            item(key = "section_pls") {
                GlasmioSidebarSectionHeader(
                    title = "プレイリスト",
                    expanded = plsExpanded,
                    onExpandedChange = { expanded -> onToggleSection("pls", !expanded) },
                )
            }

            if (plsExpanded) {
                item(key = "pls_all") {
                    GlasmioSidebarRow(
                        title = "すべてのプレイリスト",
                        symbol = SfSymbol.Layers,
                        selected = currentRoute == LiquidMusicRoute.Playlists,
                        onClick = { onNavigate(LiquidMusicRoute.Playlists) },
                    )
                }
                item(key = "pls_fav") {
                    GlasmioSidebarRow(
                        title = "お気に入りの曲",
                        symbol = SfSymbol.StarFilled,
                        selected = currentRoute == LiquidMusicRoute.Favorites,
                        onClick = { onNavigate(LiquidMusicRoute.Favorites) },
                    )
                }
                items(rootPlaylists, key = { "pl_${it.id}" }) { playlist ->
                    val target = if (playlist.isFolder) {
                        LiquidMusicRoute.FolderDetail(playlist.id)
                    } else {
                        LiquidMusicRoute.PlaylistDetail(playlist.id)
                    }
                    GlasmioSidebarRow(
                        title = playlist.name,
                        selected = currentRoute == target,
                        onClick = { onNavigate(target) },
                        leading = {
                            LiquidIcon(
                                symbol = GlassSymbol.Vector(
                                    if (playlist.isFolder) LiquidMusicIcons.Folder else LiquidMusicIcons.Plnote,
                                ),
                                contentDescription = null,
                                size = 18.dp,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        },
                    )
                }
            }

            item(key = "sidebar_spacer") {
                Spacer(Modifier.height(12.dp))
            }
        }

        // Footer profile + full settings trigger
        val avatarColor = parseAccentColor(profileAvatarColorHex)
        val displayName = userName.ifBlank { "あなた" }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onOpenProfile)
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(avatarColor),
                    contentAlignment = Alignment.Center,
                ) {
                    if (userName.isBlank()) {
                        LiquidIcon(
                            symbol = GlassSymbol.Vector(Heroicons.Solid.User),
                            contentDescription = null,
                            size = 15.dp,
                            tint = Color.White,
                        )
                    } else {
                        Text(
                            text = displayName.first().uppercaseChar().toString(),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                        )
                    }
                }
                Text(
                    text = displayName,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = colors.content,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onOpenSettings),
                contentAlignment = Alignment.Center,
            ) {
                LiquidIcon(
                    symbol = GlassSymbol.Vector(Heroicons.Solid.Cog6Tooth),
                    contentDescription = "設定",
                    size = 19.dp,
                    tint = colors.secondaryContent,
                )
            }
        }
    }
}
