package com.example.player

import android.content.Context
import android.content.Intent
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AudioOutputType {
    SPEAKER,
    BLUETOOTH,
    WIRED_HEADSET,
    USB_AUDIO,
    EXTERNAL_OTHER
}

data class AudioOutputDevice(
    val name: String = "Phone Speaker",
    val type: AudioOutputType = AudioOutputType.SPEAKER
)

/**
 * Monitors real Android audio output routing via AudioManager + AudioDeviceCallback without
 * requiring Bluetooth or runtime permissions.
 */
class AudioOutputMonitor(private val context: Context) {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val _activeDevice = MutableStateFlow(detectActiveOutputDevice())
    val activeDevice: StateFlow<AudioOutputDevice> = _activeDevice.asStateFlow()

    private val callback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
            refresh()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
            refresh()
        }
    }

    init {
        try {
            audioManager.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper()))
        } catch (_: Exception) {
            // Keep initial detected output device if registration is restricted
        }
    }

    fun refresh() {
        _activeDevice.value = detectActiveOutputDevice()
    }

    private fun detectActiveOutputDevice(): AudioOutputDevice {
        val outputs = try {
            audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList()
        } catch (_: Exception) {
            emptyList()
        }

        if (outputs.isEmpty()) {
            return AudioOutputDevice("Phone Speaker", AudioOutputType.SPEAKER)
        }

        // Priority 1: Active Bluetooth audio (A2DP, BLE Audio, Hearing Aid, SCO)
        val btTypes = buildSet {
            add(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)
            add(AudioDeviceInfo.TYPE_BLUETOOTH_SCO)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                add(AudioDeviceInfo.TYPE_HEARING_AID)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(AudioDeviceInfo.TYPE_BLE_HEADSET)
                add(AudioDeviceInfo.TYPE_BLE_SPEAKER)
            }
        }
        val bluetoothDevice = outputs.firstOrNull { it.type in btTypes }
        if (bluetoothDevice != null) {
            val cleanName = bluetoothDevice.productName?.toString()?.trim().orEmpty()
                .ifBlank { "Bluetooth Audio" }
            return AudioOutputDevice(cleanName, AudioOutputType.BLUETOOTH)
        }

        // Priority 2: USB-C Headphones / DAC
        val usbTypes = buildSet {
            add(AudioDeviceInfo.TYPE_USB_DEVICE)
            add(AudioDeviceInfo.TYPE_USB_ACCESSORY)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                add(AudioDeviceInfo.TYPE_USB_HEADSET)
            }
        }
        val usbDevice = outputs.firstOrNull { it.type in usbTypes }
        if (usbDevice != null) {
            val cleanName = usbDevice.productName?.toString()?.trim().orEmpty()
                .ifBlank { "USB-C Audio" }
            return AudioOutputDevice(cleanName, AudioOutputType.USB_AUDIO)
        }

        // Priority 3: Wired 3.5mm Headphones / Headset
        val wiredDevice = outputs.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                it.type == AudioDeviceInfo.TYPE_LINE_ANALOG
        }
        if (wiredDevice != null) {
            return AudioOutputDevice("Wired Headphones", AudioOutputType.WIRED_HEADSET)
        }

        // Priority 4: External HDMI / Dock / Line Digital
        val externalDevice = outputs.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_HDMI ||
                it.type == AudioDeviceInfo.TYPE_HDMI_ARC ||
                it.type == AudioDeviceInfo.TYPE_LINE_DIGITAL
        }
        if (externalDevice != null) {
            val cleanName = externalDevice.productName?.toString()?.trim().orEmpty()
                .ifBlank { "External Audio" }
            return AudioOutputDevice(cleanName, AudioOutputType.EXTERNAL_OTHER)
        }

        return AudioOutputDevice("Phone Speaker", AudioOutputType.SPEAKER)
    }

    /**
     * Opens Android's native system volume & audio output panel so users can seamlessly
     * switch between Bluetooth headphones, speakers, or adjust media volume.
     */
    fun openOutputSwitcher(uiContext: Context) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val intent = Intent(Settings.Panel.ACTION_VOLUME).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                uiContext.startActivity(intent)
            } else {
                audioManager.adjustStreamVolume(
                    AudioManager.STREAM_MUSIC,
                    AudioManager.ADJUST_SAME,
                    AudioManager.FLAG_SHOW_UI
                )
            }
        } catch (_: Exception) {
            audioManager.adjustStreamVolume(
                AudioManager.STREAM_MUSIC,
                AudioManager.ADJUST_SAME,
                AudioManager.FLAG_SHOW_UI
            )
        }
    }

    fun release() {
        try {
            audioManager.unregisterAudioDeviceCallback(callback)
        } catch (_: Exception) {
        }
    }
}
