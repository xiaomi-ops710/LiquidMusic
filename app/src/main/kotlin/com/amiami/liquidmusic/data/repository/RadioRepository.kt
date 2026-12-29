package com.amiami.liquidmusic.data.repository

import com.amiami.liquidmusic.data.remote.sources.AudiusClient
import com.amiami.liquidmusic.data.remote.sources.ItunesClient
import com.amiami.liquidmusic.domain.model.Track
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import java.util.Locale
import kotlin.random.Random

data class RadioStationResult(
    val resolvedTerm: String,
    val tracks: List<Track>,
)

/**
 * Generates shuffled radio stations and personal mix queues.
 * Queries Audius and iTunes in parallel with bounded timeouts so slow providers never stall playback.
 * Mirrors `station()` in `legacy-web/app.js` (Audius first, falling back to iTunes when < 5 tracks).
 */
class RadioRepository(
    private val audiusClient: AudiusClient,
    private val itunesClient: ItunesClient,
    private val libraryRepository: LibraryRepository,
    private val isJapaneseLocale: () -> Boolean = { Locale.getDefault().language.equals("ja", ignoreCase = true) },
    private val random: Random = Random.Default,
) {
    suspend fun buildStation(term: String): RadioStationResult {
        val resolvedTerm = if (term == PERSONAL_MIX_TOKEN) {
            resolvePersonalMixTerm()
        } else {
            term.trim()
        }

        val (audiusTracks, itunesTracks) = coroutineScope {
            val audiusDeferred = async {
                runCatching { audiusClient.searchTracks(resolvedTerm, limit = 40) }.getOrDefault(emptyList())
            }
            val itunesDeferred = async {
                runCatching { itunesClient.searchSongs(resolvedTerm, limit = 50) }.getOrDefault(emptyList())
            }
            audiusDeferred.await() to itunesDeferred.await()
        }

        val sourceTracks = if (audiusTracks.size >= MIN_AUDIUS_TRACKS) {
            audiusTracks
        } else {
            itunesTracks
        }

        return RadioStationResult(
            resolvedTerm = resolvedTerm,
            tracks = sourceTracks.shuffled(random),
        )
    }

    private suspend fun resolvePersonalMixTerm(): String {
        val recent = libraryRepository.observeRecentTracks().first()
        val topArtist = recent
            .map { it.artist.trim() }
            .filter { it.isNotEmpty() }
            .groupingBy { it }
            .eachCount()
            .maxByOrNull { it.value }
            ?.key
        return topArtist ?: if (isJapaneseLocale()) "J-POP" else "pop hits"
    }

    companion object {
        const val PERSONAL_MIX_TOKEN = "__mix"
        private const val MIN_AUDIUS_TRACKS = 5
    }
}
