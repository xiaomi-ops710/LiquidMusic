package com.amiami.liquidmusic.playback.output

import android.content.Context
import android.content.Intent
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.mediarouter.app.SystemOutputSwitcherDialogController
import com.amiami.liquidmusic.data.diagnostics.DiagnosticsLogger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

enum class AudioOutputType {
    SPEAKER,
    BLUETOOTH,
    WIRED_HEADSET,
    USB_AUDIO,
    CAST,
    UNKNOWN,
}

data class AudioOutputDevice(
    val id: Int = -1,
    val name: String = "",
    val type: AudioOutputType = AudioOutputType.SPEAKER,
)

/**
 * Monitors the active audio output route via [AudioDeviceCallback] and opens the OS
 * OutputSwitcher dialog via `androidx.mediarouter.app.SystemOutputSwitcherDialogController`.
 */
class OutputSwitcherController(
    context: Context,
    private val logger: DiagnosticsLogger? = null,
) {
    private val appContext: Context = context.applicationContext
    private val audioManager: AudioManager? =
        appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val isObserving = AtomicBoolean(false)

    private val _currentDevice = MutableStateFlow(AudioOutputDevice())
    val currentDevice: StateFlow<AudioOutputDevice> = _currentDevice.asStateFlow()

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            refreshCurrentDevice()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            refreshCurrentDevice()
        }
    }

    fun startObserving() {
        val manager = audioManager ?: return
        if (isObserving.compareAndSet(false, true)) {
            runCatching {
                manager.registerAudioDeviceCallback(deviceCallback, mainHandler)
            }.onFailure { error ->
                isObserving.set(false)
                logger?.warn("Failed to register AudioDeviceCallback", error)
            }
        }
        refreshCurrentDevice()
    }

    fun stopObserving() {
        val manager = audioManager ?: return
        if (isObserving.compareAndSet(true, false)) {
            runCatching { manager.unregisterAudioDeviceCallback(deviceCallback) }
        }
    }

    fun refreshCurrentDevice() {
        val manager = audioManager ?: return
        val outputs = runCatching {
            manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).map { info ->
                AudioOutputDevice(
                    id = info.id,
                    name = info.productName?.toString().orEmpty().trim(),
                    type = classifyAudioDeviceType(info.type),
                )
            }
        }.getOrDefault(emptyList())
        _currentDevice.value = selectPreferredOutput(outputs)
    }

    /**
     * Launches the platform OutputSwitcher dialog. Falls back cleanly to volume / Bluetooth
     * settings panels when unavailable on older or customized ROMs.
     */
    fun showOutputSwitcher(context: Context): Boolean {
        val shown = runCatching {
            SystemOutputSwitcherDialogController.showDialog(context)
        }.onFailure { error ->
            logger?.warn("SystemOutputSwitcherDialogController failed", error)
        }.getOrDefault(false)

        if (shown) return true

        val fallbackIntents = listOf(
            Intent(Settings.Panel.ACTION_VOLUME),
            Intent(Settings.ACTION_BLUETOOTH_SETTINGS),
        )
        for (intent in fallbackIntents) {
            val launched = runCatching {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                true
            }.getOrDefault(false)
            if (launched) return true
        }
        return false
    }

    companion object {
        fun classifyAudioDeviceType(deviceInfoType: Int): AudioOutputType = when (deviceInfoType) {
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_BLE_SPEAKER,
            AudioDeviceInfo.TYPE_BLE_BROADCAST,
            AudioDeviceInfo.TYPE_HEARING_AID,
            -> AudioOutputType.BLUETOOTH

            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_LINE_ANALOG,
            AudioDeviceInfo.TYPE_LINE_DIGITAL,
            AudioDeviceInfo.TYPE_AUX_LINE,
            -> AudioOutputType.WIRED_HEADSET

            AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_USB_ACCESSORY,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            -> AudioOutputType.USB_AUDIO

            AudioDeviceInfo.TYPE_HDMI,
            AudioDeviceInfo.TYPE_HDMI_ARC,
            AudioDeviceInfo.TYPE_HDMI_EARC,
            AudioDeviceInfo.TYPE_REMOTE_SUBMIX,
            -> AudioOutputType.CAST

            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE,
            AudioDeviceInfo.TYPE_BUILTIN_EARPIECE,
            -> AudioOutputType.SPEAKER

            else -> AudioOutputType.UNKNOWN
        }

        private fun priorityOf(type: AudioOutputType): Int = when (type) {
            AudioOutputType.BLUETOOTH -> 0
            AudioOutputType.USB_AUDIO -> 1
            AudioOutputType.WIRED_HEADSET -> 2
            AudioOutputType.CAST -> 3
            AudioOutputType.SPEAKER -> 4
            AudioOutputType.UNKNOWN -> 5
        }

        /**
         * Picks the highest-priority active output route:
         * Bluetooth -> USB Audio -> Wired Headset -> Cast/HDMI -> Built-in Speaker.
         */
        fun selectPreferredOutput(devices: List<AudioOutputDevice>): AudioOutputDevice {
            if (devices.isEmpty()) return AudioOutputDevice(type = AudioOutputType.SPEAKER)
            return devices.minByOrNull { priorityOf(it.type) }
                ?: AudioOutputDevice(type = AudioOutputType.SPEAKER)
        }
    }
}
