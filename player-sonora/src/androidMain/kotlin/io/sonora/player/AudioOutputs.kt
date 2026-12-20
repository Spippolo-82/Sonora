package io.sonora.player

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import io.sonora.core.spi.eq.AudioOutput
import io.sonora.core.spi.eq.AudioOutputKind
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/** The output the phone plays through, as it changes: Bluetooth before USB before a cable before its own speaker. */
fun audioOutputs(context: Context): Flow<AudioOutput> = callbackFlow {
    val manager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    fun current() {
        trySend(manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).mapNotNull(::outputOf).minByOrNull { it.kind.rank } ?: PHONE)
    }
    val callback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) = current()

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) = current()
    }
    manager.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper()))
    current()
    awaitClose { manager.unregisterAudioDeviceCallback(callback) }
}.distinctUntilChanged()

private val PHONE = AudioOutput("phone", "", AudioOutputKind.Phone)

private val AudioOutputKind.rank: Int
    get() = when (this) {
        AudioOutputKind.Bluetooth -> 0
        AudioOutputKind.Usb -> 1
        AudioOutputKind.Wired -> 2
        AudioOutputKind.Other -> 3
        AudioOutputKind.Phone -> 4
    }

private fun outputOf(device: AudioDeviceInfo): AudioOutput? {
    val name = device.productName?.toString()?.trim().orEmpty()
    return when (device.type) {
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_HEARING_AID -> AudioOutput("bt:$name", name, AudioOutputKind.Bluetooth)
        AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_ACCESSORY ->
            AudioOutput("usb:$name", name, AudioOutputKind.Usb)
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_LINE_ANALOG ->
            AudioOutput("wired", "", AudioOutputKind.Wired)
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> PHONE
        else -> when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && (device.type == AudioDeviceInfo.TYPE_BLE_HEADSET || device.type == AudioDeviceInfo.TYPE_BLE_SPEAKER) ->
                AudioOutput("bt:$name", name, AudioOutputKind.Bluetooth)
            else -> null
        }
    }
}
