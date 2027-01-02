/*
 * FluxMusix
 * Licensed Under GPL-3.0
 */

package com.fluxmusic.app.utils

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat

object AudioOutputHelper {

    enum class OutputKind { SPEAKER, BLUETOOTH, WIRED, USB }

    data class AudioOutputDevice(
        val id: Int,
        val name: String,
        val category: String,
        val kind: OutputKind,
        val isActive: Boolean,
        val deviceInfo: AudioDeviceInfo? = null,
    )

    fun hasBluetoothConnectPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun getSystemDeviceName(context: Context): String {
        val fromGlobal = runCatching {
            Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME)
        }.getOrNull()?.trim()
        if (!fromGlobal.isNullOrBlank()) return fromGlobal

        val fromSecure = runCatching {
            Settings.Secure.getString(context.contentResolver, "bluetooth_name")
        }.getOrNull()?.trim()
        if (!fromSecure.isNullOrBlank()) return fromSecure

        return Build.MODEL?.takeIf { it.isNotBlank() } ?: "Speaker"
    }

    @SuppressLint("MissingPermission")
    fun listOutputDevices(
        context: Context,
        audioManager: AudioManager,
        preferredDeviceId: Int? = null,
    ): List<AudioOutputDevice> {
        val rawDevices = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val systemDeviceName = getSystemDeviceName(context)
        val results = mutableListOf<AudioOutputDevice>()
        val seenKeys = mutableSetOf<String>()

        // 1. Connected Bluetooth media/LE audio outputs
        val btInfos = rawDevices.filter { info ->
            info.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                info.type == AudioDeviceInfo.TYPE_HEARING_AID ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && (
                    info.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                    info.type == AudioDeviceInfo.TYPE_BLE_SPEAKER
                )) ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    info.type == AudioDeviceInfo.TYPE_BLE_BROADCAST)
        }

        for (info in btInfos) {
            val (name, category) = resolveBluetoothNameAndCategory(context, info)
            val key = "bt:${name.lowercase()}"
            if (seenKeys.add(key)) {
                results.add(
                    AudioOutputDevice(
                        id = info.id,
                        name = name,
                        category = category,
                        kind = OutputKind.BLUETOOTH,
                        isActive = false,
                        deviceInfo = info,
                    )
                )
            }
        }

        // 2. Wired headphones / headsets / USB audio
        val wiredInfos = rawDevices.filter { info ->
            info.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                info.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                info.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                info.type == AudioDeviceInfo.TYPE_USB_DEVICE
        }

        for (info in wiredInfos) {
            val isUsb = info.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                info.type == AudioDeviceInfo.TYPE_USB_DEVICE
            val rawName = info.productName?.toString()?.trim().orEmpty()
            val cleanedName = if (rawName.isNotBlank() && !rawName.equals(Build.MODEL, ignoreCase = true)) {
                rawName
            } else if (isUsb) {
                "USB Audio"
            } else {
                "Wired Headphones"
            }
            val category = if (isUsb) "USB Audio" else "Wired Headphones"
            val key = "wired:${cleanedName.lowercase()}"
            if (seenKeys.add(key)) {
                results.add(
                    AudioOutputDevice(
                        id = info.id,
                        name = cleanedName,
                        category = category,
                        kind = if (isUsb) OutputKind.USB else OutputKind.WIRED,
                        isActive = false,
                        deviceInfo = info,
                    )
                )
            }
        }

        // 3. Built-in Speaker (always present, named dynamically from system device name)
        val speakerInfo = rawDevices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
        val speakerLabel = if (systemDeviceName.contains("speaker", ignoreCase = true)) {
            systemDeviceName
        } else {
            "$systemDeviceName Speaker"
        }
        results.add(
            AudioOutputDevice(
                id = speakerInfo?.id ?: -1,
                name = speakerLabel,
                category = "Phone Speaker",
                kind = OutputKind.SPEAKER,
                isActive = false,
                deviceInfo = speakerInfo,
            )
        )

        // Determine active output
        val activeCommId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { audioManager.communicationDevice?.id }.getOrNull()
        } else null

        val activeId = when {
            preferredDeviceId != null && results.any { it.id == preferredDeviceId } -> preferredDeviceId
            activeCommId != null && results.any { it.id == activeCommId } -> activeCommId
            results.any { it.kind == OutputKind.BLUETOOTH } -> results.first { it.kind == OutputKind.BLUETOOTH }.id
            results.any { it.kind == OutputKind.WIRED || it.kind == OutputKind.USB } ->
                results.first { it.kind == OutputKind.WIRED || it.kind == OutputKind.USB }.id
            else -> results.last().id
        }

        return results.map { it.copy(isActive = it.id == activeId) }
    }

    @SuppressLint("MissingPermission")
    private fun resolveBluetoothNameAndCategory(
        context: Context,
        info: AudioDeviceInfo,
    ): Pair<String, String> {
        val rawProduct = info.productName?.toString()?.trim().orEmpty()
        var resolvedName = rawProduct
        var majorMinorClass: Int? = null

        if (hasBluetoothConnectPermission(context)) {
            runCatching {
                val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
                val bonded = btManager?.adapter?.bondedDevices.orEmpty()
                val matched = bonded.firstOrNull { dev ->
                    val aliasOrName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        dev.alias ?: dev.name
                    } else {
                        dev.name
                    }
                    val infoAddress = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.address else null
                    (!infoAddress.isNullOrBlank() && dev.address.equals(infoAddress, ignoreCase = true)) ||
                        (rawProduct.isNotBlank() && aliasOrName.equals(rawProduct, ignoreCase = true))
                }
                if (matched != null) {
                    val aliasOrName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        matched.alias ?: matched.name
                    } else {
                        matched.name
                    }
                    if (!aliasOrName.isNullOrBlank()) resolvedName = aliasOrName.trim()
                    majorMinorClass = matched.bluetoothClass?.deviceClass
                }
            }
        }

        if (resolvedName.isBlank() || resolvedName.equals(Build.MODEL, ignoreCase = true)) {
            resolvedName = "Bluetooth Audio"
        }

        val lower = resolvedName.lowercase()
        val category = when {
            info.type == AudioDeviceInfo.TYPE_HEARING_AID -> "Hearing Aid"
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && info.type == AudioDeviceInfo.TYPE_BLE_SPEAKER -> "Bluetooth Speaker"
            lower.contains("neckband") || lower.contains("bullets") || lower.contains("rockerz") || lower.contains("collar") -> "Neckband"
            lower.contains("buds") || lower.contains("airpods") || lower.contains("pods") || lower.contains("earbud") || lower.contains("tws") || lower.contains("encos") || lower.contains("nord") -> "Earbuds"
            lower.contains("headphone") || lower.contains("headset") || lower.contains("wh-") || lower.contains("xm4") || lower.contains("xm5") || lower.contains("qc") -> "Headphones"
            lower.contains("speaker") || lower.contains("soundbar") || lower.contains("jbl") || lower.contains("boombox") || lower.contains("flip") || lower.contains("charge") || lower.contains("marshall") -> "Bluetooth Speaker"
            lower.contains("car") || lower.contains("auto") || lower.contains("my car") -> "Car Audio"
            majorMinorClass == BluetoothClass.Device.AUDIO_VIDEO_HEADPHONES -> "Headphones"
            majorMinorClass == BluetoothClass.Device.AUDIO_VIDEO_WEARABLE_HEADSET -> "Headset / Earbuds"
            majorMinorClass == BluetoothClass.Device.AUDIO_VIDEO_LOUDSPEAKER ||
                majorMinorClass == BluetoothClass.Device.AUDIO_VIDEO_PORTABLE_AUDIO ||
                majorMinorClass == BluetoothClass.Device.AUDIO_VIDEO_HIFI_AUDIO -> "Bluetooth Speaker"
            majorMinorClass == BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO -> "Car Audio"
            else -> "Bluetooth Audio"
        }

        return resolvedName to category
    }

    fun selectOutputDevice(audioManager: AudioManager, target: AudioOutputDevice): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (target.kind == OutputKind.SPEAKER) {
                    val speaker = audioManager.availableCommunicationDevices
                        .firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                    if (speaker != null) {
                        audioManager.setCommunicationDevice(speaker)
                    } else {
                        audioManager.clearCommunicationDevice()
                    }
                } else {
                    val match = audioManager.availableCommunicationDevices
                        .firstOrNull { it.id == target.id }
                        ?: target.deviceInfo
                    if (match != null) {
                        audioManager.setCommunicationDevice(match)
                    } else {
                        audioManager.clearCommunicationDevice()
                    }
                }
            } else {
                @Suppress("DEPRECATION")
                audioManager.isSpeakerphoneOn = (target.kind == OutputKind.SPEAKER)
            }
            true
        }.getOrDefault(false)
    }
}
