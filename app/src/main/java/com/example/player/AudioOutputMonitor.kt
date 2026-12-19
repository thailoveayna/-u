package com.example.player

import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaRouter2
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
    val type: AudioOutputType = AudioOutputType.SPEAKER,
    val id: Int = -1,
    val isActive: Boolean = true
)

data class AudioStudioState(
    val activeDevice: AudioOutputDevice = AudioOutputDevice(),
    val connectedDevices: List<AudioOutputDevice> = listOf(AudioOutputDevice()),
    val mediaVolume: Int = 8,
    val mediaMax: Int = 15,
    val notificationVolume: Int = 5,
    val notificationMax: Int = 15,
    val alarmVolume: Int = 6,
    val alarmMax: Int = 15,
    val isMediaMuted: Boolean = false
) {
    val mediaPercent: Int
        get() = if (mediaMax <= 0) 0 else ((mediaVolume.toFloat() / mediaMax.toFloat()) * 100f).toInt().coerceIn(0, 100)

    val notificationPercent: Int
        get() = if (notificationMax <= 0) 0 else ((notificationVolume.toFloat() / notificationMax.toFloat()) * 100f).toInt().coerceIn(0, 100)

    val alarmPercent: Int
        get() = if (alarmMax <= 0) 0 else ((alarmVolume.toFloat() / alarmMax.toFloat()) * 100f).toInt().coerceIn(0, 100)
}

/**
 * Monitors real Android audio output routing and live hardware stream volumes
 * via AudioManager + AudioDeviceCallback + Settings ContentObserver without
 * requiring Bluetooth or runtime permissions.
 */
class AudioOutputMonitor(private val context: Context) {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var lastNonZeroMediaVolume: Int = 7

    private val _studioState = MutableStateFlow(captureStudioState())
    val studioState: StateFlow<AudioStudioState> = _studioState.asStateFlow()

    private val _activeDevice = MutableStateFlow(_studioState.value.activeDevice)
    val activeDevice: StateFlow<AudioOutputDevice> = _activeDevice.asStateFlow()

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
            refresh()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
            refresh()
        }
    }

    private val volumeObserver = object : ContentObserver(mainHandler) {
        override fun onChange(selfChange: Boolean) {
            refresh()
        }
    }

    init {
        if (_studioState.value.mediaVolume > 0) {
            lastNonZeroMediaVolume = _studioState.value.mediaVolume
        }
        runCatching {
            audioManager.registerAudioDeviceCallback(deviceCallback, mainHandler)
        }
        runCatching {
            appContext.contentResolver.registerContentObserver(
                Settings.System.CONTENT_URI,
                true,
                volumeObserver
            )
        }
    }

    fun refresh() {
        val next = captureStudioState()
        if (next.mediaVolume > 0) {
            lastNonZeroMediaVolume = next.mediaVolume
        }
        _studioState.value = next
        _activeDevice.value = next.activeDevice
    }

    fun setMediaVolume(level: Int) {
        val max = runCatching { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC) }
            .getOrDefault(15)
            .coerceAtLeast(1)
        val clamped = level.coerceIn(0, max)
        if (clamped > 0) {
            lastNonZeroMediaVolume = clamped
        }
        runCatching {
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, clamped, 0)
        }
        refresh()
    }

    fun setMediaVolumeFraction(fraction: Float) {
        val max = runCatching { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC) }
            .getOrDefault(15)
            .coerceAtLeast(1)
        val target = (fraction.coerceIn(0f, 1f) * max).toInt().coerceIn(0, max)
        if (target != _studioState.value.mediaVolume) {
            setMediaVolume(target)
        }
    }

    fun toggleMediaMute() {
        val current = _studioState.value
        if (current.mediaVolume > 0) {
            lastNonZeroMediaVolume = current.mediaVolume
            setMediaVolume(0)
        } else {
            val restore = lastNonZeroMediaVolume.coerceIn(1, current.mediaMax.coerceAtLeast(1))
            setMediaVolume(restore)
        }
    }

    fun setNotificationVolume(level: Int) {
        val max = runCatching { audioManager.getStreamMaxVolume(AudioManager.STREAM_NOTIFICATION) }
            .getOrDefault(15)
            .coerceAtLeast(1)
        val clamped = level.coerceIn(0, max)
        runCatching {
            // Protected against SecurityException when device is in Do Not Disturb mode
            audioManager.setStreamVolume(AudioManager.STREAM_NOTIFICATION, clamped, 0)
        }
        refresh()
    }

    fun setAlarmVolume(level: Int) {
        val max = runCatching { audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM) }
            .getOrDefault(15)
            .coerceAtLeast(1)
        val clamped = level.coerceIn(0, max)
        runCatching {
            audioManager.setStreamVolume(AudioManager.STREAM_ALARM, clamped, 0)
        }
        refresh()
    }

    private fun captureStudioState(): AudioStudioState {
        val (active, allDevices) = detectOutputDevices()
        val mediaMax = runCatching { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC) }
            .getOrDefault(15).coerceAtLeast(1)
        val mediaVol = runCatching { audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) }
            .getOrDefault(8).coerceIn(0, mediaMax)

        val notifMax = runCatching { audioManager.getStreamMaxVolume(AudioManager.STREAM_NOTIFICATION) }
            .getOrDefault(15).coerceAtLeast(1)
        val notifVol = runCatching { audioManager.getStreamVolume(AudioManager.STREAM_NOTIFICATION) }
            .getOrDefault(5).coerceIn(0, notifMax)

        val alarmMax = runCatching { audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM) }
            .getOrDefault(15).coerceAtLeast(1)
        val alarmVol = runCatching { audioManager.getStreamVolume(AudioManager.STREAM_ALARM) }
            .getOrDefault(6).coerceIn(0, alarmMax)

        return AudioStudioState(
            activeDevice = active,
            connectedDevices = allDevices,
            mediaVolume = mediaVol,
            mediaMax = mediaMax,
            notificationVolume = notifVol,
            notificationMax = notifMax,
            alarmVolume = alarmVol,
            alarmMax = alarmMax,
            isMediaMuted = mediaVol == 0
        )
    }

    private fun detectOutputDevices(): Pair<AudioOutputDevice, List<AudioOutputDevice>> {
        val outputs = runCatching {
            audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList()
        }.getOrDefault(emptyList())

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
        val usbTypes = buildSet {
            add(AudioDeviceInfo.TYPE_USB_DEVICE)
            add(AudioDeviceInfo.TYPE_USB_ACCESSORY)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                add(AudioDeviceInfo.TYPE_USB_HEADSET)
            }
        }

        val discovered = LinkedHashMap<String, AudioOutputDevice>()

        // Collect external devices in routing priority order
        outputs.filter { it.type in btTypes }.forEach { dev ->
            val name = dev.productName?.toString()?.trim().orEmpty().ifBlank { "Bluetooth Audio" }
            discovered.putIfAbsent(
                "bt_$name",
                AudioOutputDevice(name = name, type = AudioOutputType.BLUETOOTH, id = dev.id, isActive = false)
            )
        }
        outputs.filter { it.type in usbTypes }.forEach { dev ->
            val name = dev.productName?.toString()?.trim().orEmpty().ifBlank { "USB-C Audio" }
            discovered.putIfAbsent(
                "usb_$name",
                AudioOutputDevice(name = name, type = AudioOutputType.USB_AUDIO, id = dev.id, isActive = false)
            )
        }
        outputs.filter {
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                it.type == AudioDeviceInfo.TYPE_LINE_ANALOG
        }.forEach { dev ->
            discovered.putIfAbsent(
                "wired",
                AudioOutputDevice(name = "Wired Headphones", type = AudioOutputType.WIRED_HEADSET, id = dev.id, isActive = false)
            )
        }
        outputs.filter {
            it.type == AudioDeviceInfo.TYPE_HDMI ||
                it.type == AudioDeviceInfo.TYPE_HDMI_ARC ||
                it.type == AudioDeviceInfo.TYPE_LINE_DIGITAL
        }.forEach { dev ->
            val name = dev.productName?.toString()?.trim().orEmpty().ifBlank { "External Audio" }
            discovered.putIfAbsent(
                "ext_$name",
                AudioOutputDevice(name = name, type = AudioOutputType.EXTERNAL_OTHER, id = dev.id, isActive = false)
            )
        }

        val speakerInfo = outputs.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
        discovered.putIfAbsent(
            "speaker",
            AudioOutputDevice(
                name = "Phone Speaker",
                type = AudioOutputType.SPEAKER,
                id = speakerInfo?.id ?: -1,
                isActive = false
            )
        )

        val list = discovered.values.toList()
        val activeIndex = 0 // Highest priority connected route (BT > USB > Wired > HDMI > Speaker)
        val marked = list.mapIndexed { idx, device ->
            device.copy(isActive = idx == activeIndex)
        }
        val activeDevice = marked.firstOrNull() ?: AudioOutputDevice("Phone Speaker", AudioOutputType.SPEAKER, -1, true)
        return activeDevice to marked
    }

    /**
     * Opens Android 14+ native Media Output Switcher for Bluetooth / Cast handoff,
     * falling back gracefully to Bluetooth settings on older Android versions.
     */
    fun openSystemOutputSwitcher(uiContext: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val shown = runCatching {
                MediaRouter2.getInstance(uiContext).showSystemOutputSwitcher()
            }.getOrDefault(false)
            if (shown) return
        }
        openBluetoothSettings(uiContext)
    }

    fun openBluetoothSettings(uiContext: Context) {
        runCatching {
            val intent = Intent(Settings.ACTION_BLUETOOTH_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            uiContext.startActivity(intent)
        }.onFailure {
            openSystemSoundSettings(uiContext)
        }
    }

    fun openSystemSoundSettings(uiContext: Context) {
        runCatching {
            val intent = Intent(Settings.ACTION_SOUND_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            uiContext.startActivity(intent)
        }
    }

    fun openOutputSwitcher(uiContext: Context) {
        openSystemOutputSwitcher(uiContext)
    }

    fun release() {
        runCatching {
            audioManager.unregisterAudioDeviceCallback(deviceCallback)
        }
        runCatching {
            appContext.contentResolver.unregisterContentObserver(volumeObserver)
        }
    }
}
