package com.example.engine

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.util.Log
import com.example.service.ScreenControlAction
import com.example.service.UltronAccessibilityService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.OutputStream

data class DeviceCommandResult(
    val handled: Boolean,
    val message: String,
    val openSettingsAction: String? = null
)

class UltronDeviceController(private val context: Context) {
    private val appContext = context.applicationContext
    private var torchEnabled = false

    fun isNetworkOnline(): Boolean {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun hasOverlayPermission(): Boolean = Settings.canDrawOverlays(appContext)

    fun isAccessibilityReady(): Boolean = UltronAccessibilityService.isAccessibilityEnabled(appContext)

    fun openOverlayPermissionSettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${appContext.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        appContext.startActivity(intent)
    }

    fun openAccessibilitySettings() {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        appContext.startActivity(intent)
    }

    fun openSystemSettings(action: String): Boolean {
        return try {
            val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            appContext.startActivity(intent)
            true
        } catch (e: Exception) {
            Log.w("DeviceController", "Unable to open settings $action", e)
            false
        }
    }

    fun setFlashlight(enable: Boolean): String {
        return try {
            val camMgr = appContext.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val backCamId = camMgr.cameraIdList.firstOrNull { id ->
                val chars = camMgr.getCameraCharacteristics(id)
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val facing = chars.get(CameraCharacteristics.LENS_FACING)
                hasFlash && facing == CameraCharacteristics.LENS_FACING_BACK
            } ?: camMgr.cameraIdList.firstOrNull()
            if (backCamId != null) {
                camMgr.setTorchMode(backCamId, enable)
                torchEnabled = enable
                if (enable) "Flashlight beam activated." else "Flashlight beam deactivated."
            } else {
                "No camera torch hardware detected on this device."
            }
        } catch (e: Exception) {
            "Flashlight control unavailable: ${e.localizedMessage ?: "hardware busy"}"
        }
    }

    fun adjustVolume(direction: Int): String {
        val audio = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
        val cur = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        return "Media volume calibrated to $cur / $max."
    }

    fun getDeviceTelemetry(): String {
        val batteryIntent = appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else -1
        val online = isNetworkOnline()
        val overlay = hasOverlayPermission()
        val a11y = isAccessibilityReady()
        return buildString {
            append("Device Telemetry Report:\n")
            append("• Model: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE})\n")
            if (pct >= 0) append("• Battery Core: $pct%\n")
            append("• Network Link: ${if (online) "ONLINE" else "OFFLINE"}\n")
            append("• 50% Holo Overlay Permission: ${if (overlay) "GRANTED" else "PENDING"}\n")
            append("• Screen Accessibility Control: ${if (a11y) "ACTIVE" else "PENDING"}")
        }
    }

    fun launchAppByName(appQuery: String): String {
        val pm = appContext.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN, null).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(mainIntent, 0)
        }
        val query = appQuery.lowercase().trim()
        val match = apps.firstOrNull { info ->
            val label = info.loadLabel(pm).toString().lowercase()
            label == query || label.contains(query)
        }
        return if (match != null) {
            val launch = pm.getLaunchIntentForPackage(match.activityInfo.packageName)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                appContext.startActivity(launch)
                "Launching ${match.loadLabel(pm)}."
            } else {
                "Found ${match.loadLabel(pm)}, but it exposes no launcher entry."
            }
        } else {
            "No installed app matching '$appQuery' found."
        }
    }

    fun dialPhone(number: String): String {
        val clean = number.filter { it.isDigit() || it == '+' || it == '*' || it == '#' }
        if (clean.isBlank()) return "Please provide a valid phone number."
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$clean"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        appContext.startActivity(intent)
        return "Opening phone dialer for $clean."
    }

    fun setAlarm(hour: Int, minute: Int, label: String = "Ultron Alert"): String {
        return try {
            val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, hour.coerceIn(0, 23))
                putExtra(AlarmClock.EXTRA_MINUTES, minute.coerceIn(0, 59))
                putExtra(AlarmClock.EXTRA_MESSAGE, label)
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(intent)
            "Alarm configured for %02d:%02d.".format(hour.coerceIn(0, 23), minute.coerceIn(0, 59))
        } catch (e: Exception) {
            "Unable to launch Clock app for alarm: ${e.localizedMessage}"
        }
    }

    fun openExternalUrl(url: String): Boolean {
        return try {
            val normalized = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(normalized))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            appContext.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun saveBitmapToGallery(bitmap: Bitmap, fileNameBase: String): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                val safeName = fileNameBase.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(40)
                    .ifBlank { "ultron_blueprint" }
                val fileName = "${safeName}_${System.currentTimeMillis()}.png"
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/UltronAI")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                }
                val resolver = appContext.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: error("MediaStore refused image creation.")
                val out: OutputStream = resolver.openOutputStream(uri)
                    ?: error("Unable to open gallery output stream.")
                out.use { stream ->
                    if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) {
                        error("PNG compression failed.")
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                }
                Result.success("Saved 3D Blueprint to Gallery (Pictures/UltronAI/$fileName)")
            } catch (e: Exception) {
                Log.e("DeviceController", "Failed saving blueprint to gallery", e)
                Result.failure(e)
            }
        }

    fun tryHandleDeviceCommand(rawInput: String): DeviceCommandResult? {
        val lower = rawInput.lowercase().trim()

        // Flashlight
        if (lower.contains("flashlight") || lower.contains("torch") || lower.contains("light on") || lower.contains("light off")) {
            val turnOn = !lower.contains("off") && !lower.contains("band")
            return DeviceCommandResult(true, setFlashlight(turnOn))
        }

        // Volume controls
        if (lower.contains("volume up") || lower.contains("increase volume") || lower.contains("awaz badhao")) {
            return DeviceCommandResult(true, adjustVolume(AudioManager.ADJUST_RAISE))
        }
        if (lower.contains("volume down") || lower.contains("decrease volume") || lower.contains("awaz kam")) {
            return DeviceCommandResult(true, adjustVolume(AudioManager.ADJUST_LOWER))
        }
        if (lower.contains("mute volume") || lower.contains("silent phone")) {
            return DeviceCommandResult(true, adjustVolume(AudioManager.ADJUST_MUTE))
        }

        // Device telemetry
        if (lower.contains("battery") || lower.contains("device status") || lower.contains("system status") || lower.contains("telemetry")) {
            return DeviceCommandResult(true, getDeviceTelemetry())
        }

        // Accessibility screen reading & full OS control
        if (lower.contains("inspect screen") || lower.contains("ui tree") || lower.contains("screen elements")) {
            val svc = UltronAccessibilityService.instance
            return if (svc != null) {
                val nodes = svc.inspectScreenUiTree()
                DeviceCommandResult(true, "Screen UI (${svc.getActivePackageName()}):\n${svc.formatUiTreeForAgent(nodes)}")
            } else {
                DeviceCommandResult(
                    true,
                    "Enable 'Ultron AI Screen Control' in Accessibility Settings to inspect interactive UI trees.",
                    openSettingsAction = Settings.ACTION_ACCESSIBILITY_SETTINGS
                )
            }
        }
        if (lower.contains("read screen") || lower.contains("screen par kya") || lower.contains("what is on screen")) {
            val svc = UltronAccessibilityService.instance
            return if (svc != null) {
                DeviceCommandResult(true, "Screen Capture (${svc.getActivePackageName()}):\n${svc.readVisibleScreenText()}")
            } else {
                DeviceCommandResult(
                    true,
                    "Enable 'Ultron AI Screen Control' in Accessibility Settings so I can inspect and control your screen.",
                    openSettingsAction = Settings.ACTION_ACCESSIBILITY_SETTINGS
                )
            }
        }
        if (lower.startsWith("type ") || lower.startsWith("write ")) {
            val textToType = rawInput.substringAfter(" ").trim()
            val svc = UltronAccessibilityService.instance
            return if (svc != null && textToType.isNotBlank()) {
                val ok = svc.typeTextIntoFocusedOrBestField(textToType)
                DeviceCommandResult(true, if (ok) "Typed '$textToType' into active input field." else "No editable input field found on screen.")
            } else {
                DeviceCommandResult(true, "Grant Accessibility permission to type into apps.", Settings.ACTION_ACCESSIBILITY_SETTINGS)
            }
        }
        val swipeMatch = Regex("^swipe\\s+(up|down|left|right)$", RegexOption.IGNORE_CASE).find(lower)
        if (swipeMatch != null) {
            val dir = swipeMatch.groupValues[1].uppercase()
            val svc = UltronAccessibilityService.instance
            return if (svc != null) {
                val ok = svc.swipeDirection(dir)
                DeviceCommandResult(true, if (ok) "Swiped $dir on screen." else "Swipe failed.")
            } else {
                DeviceCommandResult(true, "Grant Accessibility permission to swipe on screen.", Settings.ACTION_ACCESSIBILITY_SETTINGS)
            }
        }
        if (lower.contains("scroll down") || lower.contains("niche scroll")) {
            val svc = UltronAccessibilityService.instance
            return if (svc != null) {
                val ok = svc.executeAction(ScreenControlAction.SCROLL_DOWN)
                DeviceCommandResult(true, if (ok) "Scrolled screen down." else "Nothing scrollable detected here.")
            } else {
                DeviceCommandResult(true, "Grant Accessibility permission in Settings for screen scrolling.", Settings.ACTION_ACCESSIBILITY_SETTINGS)
            }
        }
        if (lower.contains("scroll up") || lower.contains("upar scroll")) {
            val svc = UltronAccessibilityService.instance
            return if (svc != null) {
                val ok = svc.executeAction(ScreenControlAction.SCROLL_UP)
                DeviceCommandResult(true, if (ok) "Scrolled screen up." else "Nothing scrollable detected here.")
            } else {
                DeviceCommandResult(true, "Grant Accessibility permission in Settings for screen scrolling.", Settings.ACTION_ACCESSIBILITY_SETTINGS)
            }
        }
        if (lower == "go back" || lower == "press back" || lower == "back karo") {
            val svc = UltronAccessibilityService.instance
            return if (svc != null) {
                svc.executeAction(ScreenControlAction.BACK)
                DeviceCommandResult(true, "Executed Back navigation.")
            } else {
                DeviceCommandResult(true, "Grant Accessibility permission to press Back globally.", Settings.ACTION_ACCESSIBILITY_SETTINGS)
            }
        }
        if (lower == "go home" || lower == "home screen") {
            val svc = UltronAccessibilityService.instance
            return if (svc != null) {
                svc.executeAction(ScreenControlAction.HOME)
                DeviceCommandResult(true, "Navigated to Home screen.")
            } else {
                DeviceCommandResult(true, "Grant Accessibility permission to navigate Home.", Settings.ACTION_ACCESSIBILITY_SETTINGS)
            }
        }
        if (lower == "recents" || lower == "recent apps") {
            val svc = UltronAccessibilityService.instance
            return if (svc != null) {
                svc.executeAction(ScreenControlAction.RECENTS)
                DeviceCommandResult(true, "Opened recent apps switcher.")
            } else {
                DeviceCommandResult(true, "Grant Accessibility permission to open Recents.", Settings.ACTION_ACCESSIBILITY_SETTINGS)
            }
        }
        if (lower.contains("quick settings")) {
            val svc = UltronAccessibilityService.instance
            return if (svc != null) {
                svc.executeAction(ScreenControlAction.QUICK_SETTINGS)
                DeviceCommandResult(true, "Opened Quick Settings panel.")
            } else {
                DeviceCommandResult(true, "Grant Accessibility permission to open Quick Settings.", Settings.ACTION_ACCESSIBILITY_SETTINGS)
            }
        }
        if (lower == "lock screen" || lower == "screen lock karo") {
            val svc = UltronAccessibilityService.instance
            return if (svc != null) {
                svc.executeAction(ScreenControlAction.LOCK_SCREEN)
                DeviceCommandResult(true, "Screen locked.")
            } else {
                DeviceCommandResult(true, "Grant Accessibility permission to lock screen.", Settings.ACTION_ACCESSIBILITY_SETTINGS)
            }
        }
        if (lower.contains("open notification") || lower.contains("notifications")) {
            val svc = UltronAccessibilityService.instance
            if (svc != null) {
                svc.executeAction(ScreenControlAction.NOTIFICATIONS)
                return DeviceCommandResult(true, "Opened notification shade.")
            }
        }
        if (lower.startsWith("tap ") || lower.startsWith("click ")) {
            val target = rawInput.substringAfter(" ").trim()
            val svc = UltronAccessibilityService.instance
            return if (svc != null && target.isNotBlank()) {
                val ok = svc.tapNodeByText(target)
                DeviceCommandResult(true, if (ok) "Tapped '$target' on screen." else "Could not find clickable element '$target'.")
            } else {
                DeviceCommandResult(true, "Grant Accessibility permission to tap UI elements.", Settings.ACTION_ACCESSIBILITY_SETTINGS)
            }
        }

        // Settings shortcuts
        if (lower.contains("wifi settings") || lower.contains("wi-fi settings") || lower.contains("open wifi")) {
            openSystemSettings(Settings.ACTION_WIFI_SETTINGS)
            return DeviceCommandResult(true, "Opened Wi-Fi settings panel.")
        }
        if (lower.contains("bluetooth settings") || lower.contains("open bluetooth")) {
            openSystemSettings(Settings.ACTION_BLUETOOTH_SETTINGS)
            return DeviceCommandResult(true, "Opened Bluetooth settings panel.")
        }
        if (lower.contains("accessibility settings")) {
            openAccessibilitySettings()
            return DeviceCommandResult(true, "Opened Android Accessibility settings.")
        }
        if (lower.contains("overlay permission") || lower.contains("floating permission")) {
            openOverlayPermissionSettings()
            return DeviceCommandResult(true, "Opened Floating Hologram Overlay permission.")
        }

        // Alarm parsing: "set alarm for 7:30" or "alarm 06:15"
        val alarmMatch = Regex("alarm.*?(\\d{1,2})[:.](\\d{2})").find(lower)
        if (alarmMatch != null) {
            val h = alarmMatch.groupValues[1].toIntOrNull() ?: 7
            val m = alarmMatch.groupValues[2].toIntOrNull() ?: 0
            return DeviceCommandResult(true, setAlarm(h, m))
        }

        // Dial number: "call 123456" or "dial +92..."
        val dialMatch = Regex("^(?:call|dial)\\s+([+\\d\\s\\-]{3,})$").find(lower)
        if (dialMatch != null) {
            return DeviceCommandResult(true, dialPhone(dialMatch.groupValues[1]))
        }

        // Open app: "open whatsapp", "launch youtube", "open calculator"
        val appMatch = Regex("^(?:open|launch|start|kholo)\\s+([a-zA-Z0-9 ._-]{2,32})$").find(lower)
        if (appMatch != null && !lower.contains(".") && !lower.contains("http") && !lower.contains("website")) {
            val targetApp = appMatch.groupValues[1].trim()
            return DeviceCommandResult(true, launchAppByName(targetApp))
        }

        return null
    }
}
