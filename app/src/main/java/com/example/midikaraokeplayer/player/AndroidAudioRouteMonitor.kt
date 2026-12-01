package com.example.midikaraokeplayer.player

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AudioRouteInfo(
    val isBluetoothOutput: Boolean = false,
    val isExternalWiredOrUsb: Boolean = false,
    val activeDeviceType: Int = AudioDeviceInfo.TYPE_UNKNOWN,
    val deviceName: String? = null,
    val recommendedSampleRateHz: Int = 44100,
    val outputDeviceId: Int? = null
)

/**
 * Monitors Android output audio routing changes (Bluetooth A2DP/BLE speakers, USB DACs,
 * wired headphones, HDMI, and built-in speakers) so synthesizers and mic monitoring
 * automatically re-route, adjust buffer/latency profiles, and match device sample rates.
 */
class AndroidAudioRouteMonitor(private val context: Context) {

    companion object {
        // Android 12+ / 13+ BLE Audio device type constants
        private const val TYPE_BLE_HEADSET_CONST = 26
        private const val TYPE_BLE_SPEAKER_CONST = 27
        private const val TYPE_BLE_BROADCAST_CONST = 30

        fun isBluetoothDeviceType(type: Int): Boolean {
            return type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                type == TYPE_BLE_HEADSET_CONST ||
                type == TYPE_BLE_SPEAKER_CONST ||
                type == TYPE_BLE_BROADCAST_CONST
        }

        fun isExternalAudioDeviceType(type: Int): Boolean {
            if (isBluetoothDeviceType(type)) return true
            return type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                type == AudioDeviceInfo.TYPE_USB_DEVICE ||
                type == AudioDeviceInfo.TYPE_USB_ACCESSORY ||
                type == AudioDeviceInfo.TYPE_HDMI ||
                type == AudioDeviceInfo.TYPE_HDMI_ARC ||
                type == AudioDeviceInfo.TYPE_LINE_ANALOG ||
                type == AudioDeviceInfo.TYPE_LINE_DIGITAL ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && type == AudioDeviceInfo.TYPE_USB_HEADSET) ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && type == AudioDeviceInfo.TYPE_HEARING_AID)
        }

        fun devicePriority(type: Int): Int {
            return when (type) {
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                TYPE_BLE_SPEAKER_CONST,
                TYPE_BLE_HEADSET_CONST,
                TYPE_BLE_BROADCAST_CONST -> 100
                AudioDeviceInfo.TYPE_USB_DEVICE,
                AudioDeviceInfo.TYPE_USB_ACCESSORY -> 90
                AudioDeviceInfo.TYPE_WIRED_HEADSET,
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> 80
                AudioDeviceInfo.TYPE_LINE_ANALOG,
                AudioDeviceInfo.TYPE_LINE_DIGITAL -> 75
                AudioDeviceInfo.TYPE_HDMI,
                AudioDeviceInfo.TYPE_HDMI_ARC -> 70
                AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> 60
                AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> 20
                AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> 10
                else -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && type == AudioDeviceInfo.TYPE_USB_HEADSET) 92
                    else if (isExternalAudioDeviceType(type)) 50
                    else 5
                }
            }
        }

        fun resolveSampleRateForDevice(
            nativeRateHz: Int,
            deviceSampleRates: IntArray?,
            isBluetooth: Boolean
        ): Int {
            val rates = deviceSampleRates
            if (rates != null && rates.isNotEmpty()) {
                val has48k = rates.any { it == 48000 }
                val has44k = rates.any { it == 44100 }
                if (has48k && (nativeRateHz == 48000 || isBluetooth || !has44k)) return 48000
                if (has44k) return 44100
            }
            return if (nativeRateHz == 48000) 48000 else 44100
        }

        fun isBluetoothOutputActive(context: Context): Boolean {
            return runCatching {
                val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
                val devices = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                devices.any { isBluetoothDeviceType(it.type) }
            }.getOrDefault(false)
        }
    }

    private val audioManager = runCatching {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }.getOrNull()

    private val _routeInfo = MutableStateFlow(AudioRouteInfo())
    val routeInfo: StateFlow<AudioRouteInfo> = _routeInfo.asStateFlow()

    @Volatile
    var preferredOutputDevice: AudioDeviceInfo? = null
        private set

    private var onRouteChangedCallback: ((AudioRouteInfo) -> Unit)? = null
    private var isRegistered = false

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            refreshRoute(notifyIfChanged = true)
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            refreshRoute(notifyIfChanged = true)
        }
    }

    fun start(onRouteChanged: ((AudioRouteInfo) -> Unit)? = null) {
        onRouteChangedCallback = onRouteChanged
        refreshRoute(notifyIfChanged = false)
        if (!isRegistered) {
            runCatching {
                val handler = Handler(Looper.getMainLooper())
                audioManager?.registerAudioDeviceCallback(deviceCallback, handler)
                isRegistered = true
            }
        }
    }

    fun stop() {
        if (isRegistered) {
            runCatching {
                audioManager?.unregisterAudioDeviceCallback(deviceCallback)
            }
            isRegistered = false
        }
        onRouteChangedCallback = null
    }

    fun refreshRoute(notifyIfChanged: Boolean = false): AudioRouteInfo {
        val am = audioManager ?: return _routeInfo.value
        val previous = _routeInfo.value
        val next = runCatching {
            val devices = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            val best = devices.maxByOrNull { devicePriority(it.type) }
            preferredOutputDevice = best
            val bestType = best?.type ?: AudioDeviceInfo.TYPE_UNKNOWN
            val isBt = best != null && isBluetoothDeviceType(bestType)
            val isExt = best != null && isExternalAudioDeviceType(bestType)
            val nativeRate = am.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)?.toIntOrNull() ?: 44100
            val deviceRates = runCatching { best?.sampleRates }.getOrNull()
            val recommendedRate = resolveSampleRateForDevice(nativeRate, deviceRates, isBt)
            AudioRouteInfo(
                isBluetoothOutput = isBt,
                isExternalWiredOrUsb = isExt && !isBt,
                activeDeviceType = bestType,
                deviceName = best?.productName?.toString()?.takeIf { it.isNotBlank() },
                recommendedSampleRateHz = recommendedRate,
                outputDeviceId = best?.id
            )
        }.getOrDefault(previous)

        if (next != previous) {
            _routeInfo.value = next
            if (notifyIfChanged) {
                onRouteChangedCallback?.invoke(next)
            }
        }
        return next
    }
}
