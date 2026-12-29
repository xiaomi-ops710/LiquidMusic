package com.amiami.liquidmusic.ui.icons

import androidx.compose.ui.graphics.vector.ImageVector
import io.github.neoruaa.glasmio.icons.GlasmioIconResolver
import io.github.neoruaa.glasmio.icons.MaterialGlasmioIconResolver

/**
 * Custom GlasmioIconResolver that prioritizes Heroicons v2.2.0 (MIT License) for standard UI and
 * navigation symbols, falls back to LiquidMusic's own music-specific SVG vectors (harmonized to
 * Heroicons 24px balance), and finally Apache-2.0 Material icons.
 *
 * Returning a non-null ImageVector for every name guarantees that Glasmio's SfIconContent
 * short-circuits before attempting to read Apple CoreGlyphs-derived SFCompose assets.
 */
object LiquidMusicIconResolver : GlasmioIconResolver {
    override fun resolve(systemName: String): ImageVector = when (systemName) {
        // Navigation & Bottom Tabs (all 4 tabs always use Solid / Filled icons)
        "magnifyingglass" -> Heroicons.Solid.MagnifyingGlass
        "house", "music.house" -> Heroicons.Outline.Home
        "house.fill", "music.house.fill" -> Heroicons.Solid.Home
        "square.grid.2x2", "safari" -> Heroicons.Outline.Squares2x2
        "square.grid.2x2.fill", "safari.fill" -> Heroicons.Solid.Squares2x2
        "dot.radiowaves.left.and.right", "radio.fill" -> Heroicons.Solid.Signal
        "music.note.square.stack" -> LiquidMusicIcons.Library
        "music.note.square.stack.fill" -> LiquidMusicIcons.Ptlib
        "sidebar.left" -> LiquidMusicIcons.Sidebar
        "rectangle.topthird.inset.filled" -> LiquidMusicIcons.Tabbar
        "square.grid.3x3" -> LiquidMusicIcons.Grid9
        "checklist" -> LiquidMusicIcons.Checklist

        // General UI & Chevrons (Heroicons Outline)
        "chevron.down" -> Heroicons.Outline.ChevronDown
        "chevron.right", "chevron.forward" -> Heroicons.Outline.ChevronRight
        "chevron.left", "chevron.backward" -> Heroicons.Outline.ChevronLeft
        "xmark" -> Heroicons.Outline.XMark
        "xmark.circle" -> Heroicons.Outline.XCircle
        "xmark.circle.fill" -> Heroicons.Solid.XCircle
        "checkmark" -> Heroicons.Outline.Check
        "checkmark.circle.fill" -> Heroicons.Solid.CheckCircle
        "plus" -> Heroicons.Outline.Plus
        "ellipsis" -> Heroicons.Outline.EllipsisHorizontal
        "arrow.right", "arrow.forward" -> Heroicons.Outline.ArrowRight
        "arrow.clockwise", "arrow.2.circlepath" -> Heroicons.Outline.ArrowPath
        "arrow.up.arrow.down" -> Heroicons.Outline.ArrowsUpDown
        "line.3.horizontal" -> Heroicons.Outline.Bars3
        "pencil" -> Heroicons.Outline.Pencil
        "eye.slash" -> Heroicons.Outline.EyeSlash

        // Library & Collections
        "pin", "pin.fill" -> LiquidMusicIcons.Pin
        "clock", "clock.fill" -> Heroicons.Outline.Clock
        "mic", "mic.fill" -> LiquidMusicIcons.Mic
        "music.square" -> LiquidMusicIcons.Albsq
        "square.stack", "square.3.layers.3d", "rectangle.stack" -> Heroicons.Outline.RectangleStack
        "square.stack.fill", "rectangle.stack.fill" -> Heroicons.Solid.RectangleStack
        "music.note" -> Heroicons.Outline.MusicalNote
        "music.quarternote.3" -> Heroicons.Solid.MusicalNote
        "music.note.list" -> LiquidMusicIcons.Plnote
        "text.badge.plus" -> LiquidMusicIcons.Pladd
        "text.line.first.and.arrowtriangle.forward", "play.next" -> LiquidMusicIcons.Playnext
        "text.line.last.and.arrowtriangle.forward", "play.last" -> LiquidMusicIcons.Playlast
        "arrow.down.circle" -> Heroicons.Outline.ArrowDownCircle
        "arrow.down.circle.fill" -> Heroicons.Solid.ArrowDownCircle
        "arrow.up.doc", "tray.and.arrow.up" -> Heroicons.Outline.ArrowUpTray
        "folder" -> Heroicons.Outline.Folder
        "folder.fill" -> Heroicons.Solid.Folder
        "folder.badge.plus" -> Heroicons.Outline.FolderPlus
        "list.bullet" -> LiquidMusicIcons.QueueList

        // Playback Controls (original softly-rounded LiquidMusic vectors)
        "play", "play.fill" -> LiquidMusicIcons.TransportPlay
        "pause", "pause.fill" -> LiquidMusicIcons.TransportPause
        "backward", "backward.fill", "backward.end.fill" -> LiquidMusicIcons.TransportBack
        "forward", "forward.fill", "forward.end.fill" -> LiquidMusicIcons.TransportForward
        "shuffle" -> LiquidMusicIcons.Shuffle
        "repeat" -> LiquidMusicIcons.Repeat
        "repeat.1" -> LiquidMusicIcons.Repeat1
        "infinity" -> LiquidMusicIcons.Infinity
        "arrow.left.arrow.right", "arrow.triangle.2.circlepath" -> LiquidMusicIcons.Xfade

        // Lyrics, Queue, Output, Audio
        "quote.bubble" -> LiquidMusicIcons.Qbub
        "quote.bubble.fill" -> LiquidMusicIcons.Qbubfill
        "star" -> Heroicons.Outline.Star
        "star.fill" -> Heroicons.Solid.Star
        "heart", "heart.fill" -> Heroicons.Solid.Heart
        "square.and.arrow.up" -> Heroicons.Outline.ArrowUpOnSquare
        "trash" -> Heroicons.Outline.Trash
        "person" -> Heroicons.Outline.User
        "person.fill" -> Heroicons.Solid.User
        "speaker", "speaker.fill" -> LiquidMusicIcons.Spk
        "speaker.slash", "speaker.slash.fill" -> Heroicons.Solid.SpeakerXMark
        "speaker.wave.1", "speaker.wave.2", "speaker.wave.3",
        "speaker.wave.1.fill", "speaker.wave.2.fill", "speaker.wave.3.fill",
        -> Heroicons.Solid.SpeakerWave
        "speaker.wave.2.bubble", "hifispeaker", "hifispeaker.fill" -> LiquidMusicIcons.Spkbt
        "airplayaudio" -> LiquidMusicIcons.PlaybackDevice
        "airplayvideo" -> LiquidMusicIcons.Airplay
        "headphones" -> LiquidMusicIcons.Headphones

        // Settings & Utility
        "link" -> Heroicons.Outline.Link
        "slider.horizontal.3" -> Heroicons.Outline.AdjustmentsHorizontal
        "flame", "flame.fill" -> Heroicons.Solid.Fire
        "sparkles" -> Heroicons.Solid.Sparkles
        "gear", "gearshape", "gearshape.fill" -> Heroicons.Solid.Cog6Tooth
        "globe" -> Heroicons.Outline.GlobeAlt
        "sun.max" -> Heroicons.Outline.Sun
        "sun.max.fill" -> Heroicons.Solid.Sun
        "circle.lefthalf.filled" -> LiquidMusicIcons.Circlehalf
        "info.circle" -> Heroicons.Outline.InformationCircle
        "hand.thumbsdown" -> Heroicons.Outline.HandThumbDown

        // Apache-2.0 Material Icons fallback for all other Glasmio internal symbol names
        else -> MaterialGlasmioIconResolver.resolve(systemName)
    }
}
