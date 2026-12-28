package com.amiami.liquidmusic.ui.icons

import androidx.compose.ui.graphics.vector.ImageVector
import io.github.neoruaa.glasmio.icons.GlasmioIconResolver
import io.github.neoruaa.glasmio.icons.MaterialGlasmioIconResolver

/**
 * Custom GlasmioIconResolver that resolves all symbol names to LiquidMusic's own SVG-derived
 * ImageVectors (or Apache-2.0 Material icons fallback).
 *
 * Returning a non-null ImageVector for every name guarantees that Glasmio's SfIconContent
 * short-circuits before attempting to read Apple CoreGlyphs-derived SFCompose assets.
 */
object LiquidMusicIconResolver : GlasmioIconResolver {
    override fun resolve(systemName: String): ImageVector = when (systemName) {
        // Navigation & Tabs
        "magnifyingglass" -> LiquidMusicIcons.Search
        "house", "music.house" -> LiquidMusicIcons.House
        "house.fill", "music.house.fill" -> LiquidMusicIcons.Pthome
        "square.grid.2x2" -> LiquidMusicIcons.Grid
        "square.grid.2x2.fill" -> LiquidMusicIcons.Ptgrid
        "dot.radiowaves.left.and.right" -> LiquidMusicIcons.Radio
        "radio.fill" -> LiquidMusicIcons.Ptradio
        "music.note.square.stack" -> LiquidMusicIcons.Library
        "music.note.square.stack.fill" -> LiquidMusicIcons.Ptlib
        "sidebar.left" -> LiquidMusicIcons.Sidebar

        // General UI & Chevrons
        "chevron.down" -> LiquidMusicIcons.Chevd
        "chevron.right", "chevron.forward" -> LiquidMusicIcons.Chevr
        "chevron.left", "chevron.backward" -> LiquidMusicIcons.Chevl
        "xmark" -> LiquidMusicIcons.Xmark
        "xmark.circle" -> LiquidMusicIcons.Xcirc
        "xmark.circle.fill" -> LiquidMusicIcons.Xcircfill
        "checkmark" -> LiquidMusicIcons.Check
        "plus" -> LiquidMusicIcons.Plus
        "ellipsis" -> LiquidMusicIcons.Ellipsis
        "arrow.right", "arrow.forward" -> LiquidMusicIcons.Next

        // Library & Collections
        "pin", "pin.fill" -> LiquidMusicIcons.Pin
        "clock", "clock.fill" -> LiquidMusicIcons.Clock
        "mic", "mic.fill" -> LiquidMusicIcons.Mic
        "square.stack", "square.stack.fill", "square.3.layers.3d" -> LiquidMusicIcons.Stack
        "music.note" -> LiquidMusicIcons.Note
        "music.note.list" -> LiquidMusicIcons.Plnote
        "arrow.down.circle", "arrow.down.circle.fill" -> LiquidMusicIcons.Download
        "folder", "folder.fill" -> LiquidMusicIcons.Folder
        "list.bullet" -> LiquidMusicIcons.QueueList

        // Playback Controls
        "play", "play.fill" -> LiquidMusicIcons.Play
        "pause", "pause.fill" -> LiquidMusicIcons.Pause
        "backward", "backward.fill", "backward.end.fill" -> LiquidMusicIcons.Back
        "forward", "forward.fill", "forward.end.fill" -> LiquidMusicIcons.Fwd
        "shuffle" -> LiquidMusicIcons.Shuffle
        "repeat" -> LiquidMusicIcons.Repeat
        "repeat.1" -> LiquidMusicIcons.Repeat1
        "infinity" -> LiquidMusicIcons.Infinity

        // Lyrics, Queue, Output, Audio
        "quote.bubble" -> LiquidMusicIcons.Qbub
        "quote.bubble.fill" -> LiquidMusicIcons.Qbubfill
        "star" -> LiquidMusicIcons.Star
        "star.fill" -> LiquidMusicIcons.Starfill
        "square.and.arrow.up" -> LiquidMusicIcons.Share
        "trash" -> LiquidMusicIcons.Trash
        "person" -> LiquidMusicIcons.Person2
        "person.fill" -> LiquidMusicIcons.Person
        "speaker", "speaker.fill" -> LiquidMusicIcons.Spk
        "speaker.wave.1", "speaker.wave.2", "speaker.wave.3",
        "speaker.wave.1.fill", "speaker.wave.2.fill", "speaker.wave.3.fill",
        -> LiquidMusicIcons.Spkw
        "airplayaudio" -> LiquidMusicIcons.Airaudio
        "airplayvideo" -> LiquidMusicIcons.Airplay
        "headphones" -> LiquidMusicIcons.Headphones

        // Settings & Utility
        "link" -> LiquidMusicIcons.Link
        "slider.horizontal.3" -> LiquidMusicIcons.Sliders
        "flame", "flame.fill" -> LiquidMusicIcons.Flame
        "gear", "gearshape", "gearshape.fill" -> LiquidMusicIcons.Gear
        "globe" -> LiquidMusicIcons.Globe
        "sun.max" -> LiquidMusicIcons.Sun
        "sun.max.fill" -> LiquidMusicIcons.Sunfill
        "circle.lefthalf.filled" -> LiquidMusicIcons.Circlehalf
        "info.circle" -> LiquidMusicIcons.Info
        "hand.thumbsdown" -> LiquidMusicIcons.Thumbd

        // Apache-2.0 Material Icons fallback for all other Glasmio internal symbol names
        else -> MaterialGlasmioIconResolver.resolve(systemName)
    }
}
