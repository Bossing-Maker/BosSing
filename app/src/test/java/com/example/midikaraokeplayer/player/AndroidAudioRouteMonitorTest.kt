package com.example.midikaraokeplayer.player

import android.media.AudioDeviceInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AndroidAudioRouteMonitorTest {

    @Test
    fun testIsBluetoothDeviceType() {
        assertTrue(AndroidAudioRouteMonitor.isBluetoothDeviceType(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP))
        assertTrue(AndroidAudioRouteMonitor.isBluetoothDeviceType(AudioDeviceInfo.TYPE_BLUETOOTH_SCO))
        assertTrue(AndroidAudioRouteMonitor.isBluetoothDeviceType(26)) // TYPE_BLE_HEADSET
        assertTrue(AndroidAudioRouteMonitor.isBluetoothDeviceType(27)) // TYPE_BLE_SPEAKER
        assertTrue(AndroidAudioRouteMonitor.isBluetoothDeviceType(30)) // TYPE_BLE_BROADCAST

        assertFalse(AndroidAudioRouteMonitor.isBluetoothDeviceType(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER))
        assertFalse(AndroidAudioRouteMonitor.isBluetoothDeviceType(AudioDeviceInfo.TYPE_WIRED_HEADPHONES))
        assertFalse(AndroidAudioRouteMonitor.isBluetoothDeviceType(AudioDeviceInfo.TYPE_USB_DEVICE))
    }

    @Test
    fun testIsExternalAudioDeviceType() {
        assertTrue(AndroidAudioRouteMonitor.isExternalAudioDeviceType(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP))
        assertTrue(AndroidAudioRouteMonitor.isExternalAudioDeviceType(AudioDeviceInfo.TYPE_USB_DEVICE))
        assertTrue(AndroidAudioRouteMonitor.isExternalAudioDeviceType(AudioDeviceInfo.TYPE_WIRED_HEADSET))
        assertTrue(AndroidAudioRouteMonitor.isExternalAudioDeviceType(AudioDeviceInfo.TYPE_WIRED_HEADPHONES))
        assertTrue(AndroidAudioRouteMonitor.isExternalAudioDeviceType(AudioDeviceInfo.TYPE_HDMI))

        assertFalse(AndroidAudioRouteMonitor.isExternalAudioDeviceType(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER))
        assertFalse(AndroidAudioRouteMonitor.isExternalAudioDeviceType(AudioDeviceInfo.TYPE_BUILTIN_EARPIECE))
    }

    @Test
    fun testDevicePriorityOrdering() {
        val btA2dp = AndroidAudioRouteMonitor.devicePriority(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)
        val usb = AndroidAudioRouteMonitor.devicePriority(AudioDeviceInfo.TYPE_USB_DEVICE)
        val wired = AndroidAudioRouteMonitor.devicePriority(AudioDeviceInfo.TYPE_WIRED_HEADPHONES)
        val hdmi = AndroidAudioRouteMonitor.devicePriority(AudioDeviceInfo.TYPE_HDMI)
        val btSco = AndroidAudioRouteMonitor.devicePriority(AudioDeviceInfo.TYPE_BLUETOOTH_SCO)
        val speaker = AndroidAudioRouteMonitor.devicePriority(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)

        assertTrue(btA2dp > usb)
        assertTrue(usb > wired)
        assertTrue(wired > hdmi)
        assertTrue(hdmi > btSco)
        assertTrue(btSco > speaker)
    }

    @Test
    fun testResolveSampleRateForDevice() {
        // Bluetooth devices supporting 48kHz should prefer 48000Hz even if native rate is 44100Hz
        assertEquals(
            48000,
            AndroidAudioRouteMonitor.resolveSampleRateForDevice(
                nativeRateHz = 44100,
                deviceSampleRates = intArrayOf(44100, 48000),
                isBluetooth = true
            )
        )
        // Non-Bluetooth device with 44100Hz native rate keeps 44100Hz when supported
        assertEquals(
            44100,
            AndroidAudioRouteMonitor.resolveSampleRateForDevice(
                nativeRateHz = 44100,
                deviceSampleRates = intArrayOf(44100, 48000),
                isBluetooth = false
            )
        )
        // Only 48kHz supported on device -> selects 48000Hz
        assertEquals(
            48000,
            AndroidAudioRouteMonitor.resolveSampleRateForDevice(
                nativeRateHz = 44100,
                deviceSampleRates = intArrayOf(48000),
                isBluetooth = false
            )
        )
        // Null/empty device sample rates -> respects nativeRateHz fallback (48k or 44.1k)
        assertEquals(48000, AndroidAudioRouteMonitor.resolveSampleRateForDevice(48000, null, false))
        assertEquals(44100, AndroidAudioRouteMonitor.resolveSampleRateForDevice(44100, intArrayOf(), false))
    }
}
