package com.amiami.liquidmusic.playback.audiofx

import com.amiami.liquidmusic.domain.model.EqualizerPreset
import com.amiami.liquidmusic.domain.model.SpatialReverbPreset

data class EqualizerBandInfo(
    val index: Int,
    val centerFreqHz: Int,
    val label: String,
    val levelMb: Int,
)

data class AudioEffectState(
    val audioSessionId: Int = 0,
    val autoHeadroomEnabled: Boolean = true,
    val headroomGain: Float = 1.0f,
    val headroomAttenuationDb: Float = 0f,
    val equalizerSupported: Boolean = false,
    val equalizerEnabled: Boolean = false,
    val isExtendedBandEngine: Boolean = false,
    val preset: EqualizerPreset = EqualizerPreset.FLAT,
    val minBandLevelMb: Int = -1500,
    val maxBandLevelMb: Int = 1500,
    val bands: List<EqualizerBandInfo> = emptyList(),
    val preampSupported: Boolean = false,
    val preampMb: Int = 0,
    val bassBoostSupported: Boolean = false,
    val bassBoostEnabled: Boolean = false,
    val bassBoostStrength: Int = 0,
    val loudnessSupported: Boolean = false,
    val loudnessEnabled: Boolean = false,
    val loudnessTargetGainMb: Int = 0,
    val virtualizerSupported: Boolean = false,
    val virtualizerEnabled: Boolean = false,
    val virtualizerStrength: Int = 0,
    val reverbSupported: Boolean = false,
    val reverbPreset: SpatialReverbPreset = SpatialReverbPreset.NONE,
)
