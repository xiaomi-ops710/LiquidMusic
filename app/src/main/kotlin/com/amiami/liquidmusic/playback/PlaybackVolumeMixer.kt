package com.amiami.liquidmusic.playback

/**
 * Pure thread-safe volume mixer combining independent playback envelope stages without allowing any
 * subsystem (crossfade or sleep timer fade-out) to overwrite the other's multiplier.
 *
 * EQ, bass boost, stereo widening, loudness boost, auto-headroom attenuation, and soft limiting
 * are handled synchronously sample-by-sample inside `LiquidMusicDspAudioProcessor` rather than via
 * `AudioTrack.setVolume()`, so transition ducking and external headroom multipliers are no longer
 * needed here.
 *
 * Effective volume formula:
 * `effective = (baseVolume * crossfadeMultiplier * sleepFadeMultiplier).coerceIn(0f, 1f)`
 */
class PlaybackVolumeMixer(
    initialBaseVolume: Float = 1.0f,
) {
    private val lock = Any()
    private var baseVolume: Float = initialBaseVolume.coerceIn(0f, 1f)
    private var crossfadeMultiplier: Float = 1.0f
    private var sleepFadeMultiplier: Float = 1.0f

    fun setBaseVolume(volume: Float): Float = synchronized(lock) {
        baseVolume = volume.coerceIn(0f, 1f)
        computeLocked()
    }

    fun setCrossfadeMultiplier(multiplier: Float): Float = synchronized(lock) {
        crossfadeMultiplier = multiplier.coerceIn(0f, 1f)
        computeLocked()
    }

    fun setSleepFadeMultiplier(multiplier: Float): Float = synchronized(lock) {
        sleepFadeMultiplier = multiplier.coerceIn(0f, 1f)
        computeLocked()
    }

    fun currentBaseVolume(): Float = synchronized(lock) { baseVolume }
    fun currentCrossfadeMultiplier(): Float = synchronized(lock) { crossfadeMultiplier }
    fun currentSleepFadeMultiplier(): Float = synchronized(lock) { sleepFadeMultiplier }

    fun effectiveVolume(): Float = synchronized(lock) { computeLocked() }

    private fun computeLocked(): Float =
        (baseVolume * crossfadeMultiplier * sleepFadeMultiplier).coerceIn(0f, 1f)
}
