package com.example.data.device

import android.app.ActivityManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.util.Log
import com.example.data.model.DeviceActionResult
import com.example.data.model.DeviceTelemetry
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.pow

private const val TAG = "DeviceActionExecutor"
private val DIAL_DIGITS_REGEX = Regex("\\d{5,}")
private val DIAL_NUMBER_REGEX = Regex("\\+?\\d{5,}")
private val NON_PHONE_CHARS_REGEX = Regex("[^+0-9*#]")
private val ALARM_TIME_REGEX = Regex("(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?")
private val TIMER_NUM_REGEX = Regex("(\\d+)")
private val PURE_MATH_PREFIX_REGEX = Regex("^(?:calculate|calc|solve|kitna hoga|what is|=)\\s*", RegexOption.IGNORE_CASE)
private val PURE_MATH_BODY_REGEX = Regex("^[0-9.+\\-*/^()%\\s]+$")
private val UNIT_CONVERT_REGEX = Regex("(-?\\d+(?:\\.\\d+)?)\\s*(km|m|cm|mi|mile|miles|ft|feet|kg|g|lb|lbs|oz|c|f|k|gb|mb|tb|kb)\\s*(?:to|in|mein)\\s*(km|m|cm|mi|mile|miles|ft|feet|kg|g|lb|lbs|oz|c|f|k|gb|mb|tb|kb)")

class DeviceActionExecutor(private val context: Context) {

    private val appContext = context.applicationContext
    private var flashlightState = false

    fun getTelemetry(): DeviceTelemetry {
        val batteryIntent = appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else 0
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val vol = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0
        val maxVol = audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15

        val wifiManager = appContext.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val wifiOn = try {
            wifiManager?.isWifiEnabled ?: true
        } catch (_: Exception) {
            true
        }

        return DeviceTelemetry(
            batteryPercent = pct,
            isCharging = charging,
            flashlightOn = flashlightState,
            mediaVolume = vol,
            maxVolume = maxVol,
            wifiEnabled = wifiOn
        )
    }

    /**
     * Checks if a spoken/typed prompt maps directly to an instant local device action
     * so common phone controls react immediately with zero network delay.
     */
    fun tryExecuteInstantCommand(rawInput: String): DeviceActionResult? {
        val q = rawInput.lowercase(Locale.ROOT).trim()
        // Never hijack coding prompts or long multi-sentence requests that happen to mention
        // words like "battery", "time", "date", "volume", or "camera".
        if (q.length > 90 || q.contains("```") || q.contains("{") ||
            q.contains("code") || q.contains("program") || q.contains("script") ||
            q.contains("app banao") || q.contains("website") || q.contains("kotlin") ||
            q.contains("python") || q.contains("html") || q.contains("javascript") ||
            q.contains("error fix") || q.contains("debug")
        ) {
            return null
        }

        return when {
            // Flashlight ON
            (q.contains("torch") || q.contains("flash")) &&
                (q.contains("on") || q.contains("chalu") || q.contains("jala") || q.contains("start") || q.contains("open")) -> {
                toggleFlashlight(true)
            }

            // Flashlight OFF
            (q.contains("torch") || q.contains("flash")) &&
                (q.contains("off") || q.contains("band") || q.contains("close") || q.contains("stop")) -> {
                toggleFlashlight(false)
            }

            // Battery status
            q.contains("battery") || q.contains("charge") -> {
                val t = getTelemetry()
                val statusWord = if (t.isCharging) "charging par hai" else "discharging mode mein hai"
                DeviceActionResult(
                    success = true,
                    actionType = "battery",
                    summary = "Battery: ${t.batteryPercent}% (${if (t.isCharging) "Charging" else "Not charging"})",
                    spokenReply = "Aapke phone ki battery ${t.batteryPercent} percent hai aur abhi $statusWord."
                )
            }

            // Current time
            (q == "time" || q.contains("what time") || q.contains("kitne baje") || q.contains("time kya") || q.contains("samay")) -> {
                val now = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())
                DeviceActionResult(
                    success = true,
                    actionType = "time",
                    summary = "Time: $now",
                    spokenReply = "Abhi time $now hua hai."
                )
            }

            // Current date
            (q.contains("today date") || q.contains("aaj ki date") || q.contains("aaj kya tarikh") || q.contains("what date")) -> {
                val today = SimpleDateFormat("EEEE, d MMMM yyyy", Locale.getDefault()).format(Date())
                DeviceActionResult(
                    success = true,
                    actionType = "date",
                    summary = "Date: $today",
                    spokenReply = "Aaj $today hai."
                )
            }

            // Volume up / down / mute / max
            q.contains("volume") && (q.contains("up") || q.contains("badha") || q.contains("increase") || q.contains("tez")) -> {
                adjustVolume(delta = 3)
            }

            q.contains("volume") && (q.contains("down") || q.contains("kam") || q.contains("decrease") || q.contains("dheere")) -> {
                adjustVolume(delta = -3)
            }

            q.contains("volume") && (q.contains("full") || q.contains("max") || q.contains("100")) -> {
                setVolumePercent(100)
            }

            q.contains("mute") || (q.contains("volume") && (q.contains("zero") || q.contains("band") || q.contains("off"))) -> {
                setVolumePercent(0)
            }

            // Open specific apps or system panels
            q.contains("open youtube") || q.contains("youtube kholo") || q.contains("youtube chala") -> {
                openAppOrUrl("com.google.android.youtube", "https://www.youtube.com", "YouTube")
            }

            q.contains("open camera") || q.contains("camera kholo") || q.contains("selfie") -> {
                openCamera()
            }

            q.contains("open wifi") || q.contains("wifi settings") || q.contains("wifi kholo") || q.contains("wi-fi") -> {
                openSystemSettings(Settings.ACTION_WIFI_SETTINGS, "Wi-Fi Settings")
            }

            q.contains("open bluetooth") || q.contains("bluetooth") -> {
                openSystemSettings(Settings.ACTION_BLUETOOTH_SETTINGS, "Bluetooth Settings")
            }

            q.contains("open settings") || q.contains("setting kholo") || q.contains("settings") && q.contains("open") -> {
                openSystemSettings(Settings.ACTION_SETTINGS, "Settings")
            }

            q.contains("open chrome") || q.contains("browser kholo") || q.contains("chrome kholo") -> {
                openAppOrUrl("com.android.chrome", "https://www.google.com", "Chrome")
            }

            q.contains("open maps") || q.contains("google maps") || q.contains("maps kholo") -> {
                openAppOrUrl("com.google.android.apps.maps", "https://maps.google.com", "Google Maps")
            }

            q.contains("open whatsapp") || q.contains("whatsapp kholo") -> {
                openAppOrUrl("com.whatsapp", "https://web.whatsapp.com", "WhatsApp")
            }

            q.contains("open calculator") || q.contains("calculator kholo") -> {
                openCalculator()
            }

            q.contains("open play store") || q.contains("playstore") || q.contains("play store") -> {
                openAppOrUrl("com.android.vending", "https://play.google.com", "Play Store")
            }

            q.contains("display settings") || q.contains("brightness") -> {
                openSystemSettings(Settings.ACTION_DISPLAY_SETTINGS, "Display Settings")
            }

            q.contains("sound settings") -> {
                openSystemSettings(Settings.ACTION_SOUND_SETTINGS, "Sound Settings")
            }

            // Quick alarm parsing e.g. "alarm 7:30" or "alarm 7 am"
            q.contains("alarm") -> {
                parseAndSetAlarm(q)
            }

            // Timer parsing e.g. "timer 5 min"
            q.contains("timer") -> {
                parseAndSetTimer(q)
            }

            // Call / Dial phone number if digits present
            (q.contains("call") || q.contains("dial") || q.contains("phone lagao")) && DIAL_DIGITS_REGEX.containsMatchIn(q) -> {
                val number = DIAL_NUMBER_REGEX.find(q)?.value.orEmpty()
                dialNumber(number)
            }

            // Device storage & RAM (instant 0 KB offline)
            q.contains("storage") || q.contains("ram") || q.contains("memory kitni") || q == "memory" -> {
                getStorageAndRamStatus()
            }

            // Network / Internet speed check (instant 0 KB offline)
            q.contains("network status") || q.contains("internet check") || q.contains("net check") ||
                q.contains("internet status") || q.contains("wifi status") -> {
                getNetworkDiagnostic()
            }

            // Google Search explicit
            q.startsWith("search ") || q.startsWith("google ") -> {
                val term = rawInput.substringAfter(" ").trim()
                webSearch(term)
            }

            // Instant exact offline arithmetic & unit conversions (zero network latency)
            else -> tryConvertUnits(q) ?: tryEvaluateQuickMath(q)
        }
    }

    /**
     * Executes structured JSON action directives returned by Gemini AI.
     */
    fun executeActionJson(jsonStr: String): DeviceActionResult? {
        return try {
            val obj = JSONObject(jsonStr)
            when (obj.optString("type").lowercase(Locale.ROOT)) {
                "flashlight_on" -> toggleFlashlight(true)
                "flashlight_off" -> toggleFlashlight(false)
                "open_app" -> {
                    val appName = obj.optString("target", "").trim()
                    openAppByName(appName)
                }
                "open_settings" -> {
                    val section = obj.optString("target", "general").lowercase(Locale.ROOT)
                    val action = when (section) {
                        "wifi" -> Settings.ACTION_WIFI_SETTINGS
                        "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
                        "display" -> Settings.ACTION_DISPLAY_SETTINGS
                        "sound" -> Settings.ACTION_SOUND_SETTINGS
                        "battery" -> Intent.ACTION_POWER_USAGE_SUMMARY
                        else -> Settings.ACTION_SETTINGS
                    }
                    openSystemSettings(action, "${section.replaceFirstChar { it.uppercase() }} Settings")
                }
                "set_alarm" -> {
                    val hour = obj.optInt("hour", 7).coerceIn(0, 23)
                    val minute = obj.optInt("minute", 0).coerceIn(0, 59)
                    val label = obj.optString("label", "Nova Alarm")
                    setAlarm(hour, minute, label)
                }
                "set_timer" -> {
                    val seconds = obj.optInt("seconds", 60).coerceAtLeast(1)
                    val label = obj.optString("label", "Nova Timer")
                    setTimer(seconds, label)
                }
                "dial" -> {
                    val number = obj.optString("target", "").trim()
                    dialNumber(number)
                }
                "sms" -> {
                    val number = obj.optString("target", "").trim()
                    val body = obj.optString("message", "").trim()
                    composeSms(number, body)
                }
                "web_search" -> {
                    val query = obj.optString("target", "").trim()
                    webSearch(query)
                }
                "open_url" -> {
                    val url = obj.optString("target", "").trim()
                    openUrl(url)
                }
                "volume" -> {
                    val pct = obj.optInt("value", -1)
                    if (pct in 0..100) setVolumePercent(pct) else adjustVolume(2)
                }
                "battery" -> {
                    val t = getTelemetry()
                    DeviceActionResult(true, "battery", "Battery ${t.batteryPercent}%", "Battery abhi ${t.batteryPercent} percent hai.")
                }
                "open_camera" -> openCamera()
                else -> null
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to parse action JSON: $jsonStr", e)
            null
        }
    }

    fun toggleFlashlight(turnOn: Boolean): DeviceActionResult {
        return try {
            val cameraManager = appContext.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = cameraManager.cameraIdList.firstOrNull { id ->
                val chars = cameraManager.getCameraCharacteristics(id)
                chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
            if (cameraId == null) {
                DeviceActionResult(false, "flashlight", "No flashlight hardware", "Is device par flashlight available nahi hai.")
            } else {
                cameraManager.setTorchMode(cameraId, turnOn)
                flashlightState = turnOn
                val stateLabel = if (turnOn) "ON" else "OFF"
                DeviceActionResult(
                    true,
                    "flashlight",
                    "Flashlight turned $stateLabel",
                    if (turnOn) "Flashlight on kar di hai." else "Flashlight band kar di hai."
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Flashlight error", e)
            DeviceActionResult(false, "flashlight", "Flashlight unavailable", "Flashlight toggle nahi ho paya.")
        }
    }

    fun adjustVolume(delta: Int): DeviceActionResult {
        return try {
            val am = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val current = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            val next = (current + delta).coerceIn(0, max)
            am.setStreamVolume(AudioManager.STREAM_MUSIC, next, AudioManager.FLAG_SHOW_UI)
            val pct = (next * 100) / max.coerceAtLeast(1)
            DeviceActionResult(true, "volume", "Volume set to $pct%", "Media volume $pct percent kar diya hai.")
        } catch (e: Exception) {
            DeviceActionResult(false, "volume", "Volume error", "Volume change nahi ho paya.")
        }
    }

    fun setVolumePercent(percent: Int): DeviceActionResult {
        return try {
            val am = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            val target = ((percent.coerceIn(0, 100) / 100f) * max).toInt()
            am.setStreamVolume(AudioManager.STREAM_MUSIC, target, AudioManager.FLAG_SHOW_UI)
            DeviceActionResult(true, "volume", "Volume: $percent%", "Media volume $percent percent par set kar diya hai.")
        } catch (e: Exception) {
            DeviceActionResult(false, "volume", "Volume error", "Volume set nahi ho paya.")
        }
    }

    fun openCamera(): DeviceActionResult {
        return startSafeIntent(
            Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
            "camera",
            "Camera opened",
            "Camera open kar diya hai."
        )
    }

    fun openCalculator(): DeviceActionResult {
        val calcIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_APP_CALCULATOR)
        }
        return startSafeIntent(calcIntent, "app", "Calculator opened", "Calculator open kar diya hai.")
    }

    fun openSystemSettings(action: String, label: String): DeviceActionResult {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && action == Settings.ACTION_WIFI_SETTINGS) {
            Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
        } else {
            Intent(action)
        }
        return startSafeIntent(intent, "settings", "$label opened", "$label khol diya hai.")
    }

    fun openAppOrUrl(packageName: String, fallbackUrl: String, displayName: String): DeviceActionResult {
        val launchIntent = appContext.packageManager.getLaunchIntentForPackage(packageName)
        return if (launchIntent != null) {
            startSafeIntent(launchIntent, "app", "$displayName opened", "$displayName open kar diya hai.")
        } else {
            openUrl(fallbackUrl, "$displayName opened in browser")
        }
    }

    fun openAppByName(name: String): DeviceActionResult {
        val n = name.lowercase(Locale.ROOT)
        return when {
            n.contains("youtube") -> openAppOrUrl("com.google.android.youtube", "https://www.youtube.com", "YouTube")
            n.contains("chrome") || n.contains("browser") -> openAppOrUrl("com.android.chrome", "https://www.google.com", "Chrome")
            n.contains("map") -> openAppOrUrl("com.google.android.apps.maps", "https://maps.google.com", "Maps")
            n.contains("whatsapp") -> openAppOrUrl("com.whatsapp", "https://web.whatsapp.com", "WhatsApp")
            n.contains("camera") -> openCamera()
            n.contains("calc") -> openCalculator()
            n.contains("play") -> openAppOrUrl("com.android.vending", "https://play.google.com", "Play Store")
            n.contains("setting") -> openSystemSettings(Settings.ACTION_SETTINGS, "Settings")
            else -> webSearch(name)
        }
    }

    fun dialNumber(number: String): DeviceActionResult {
        val clean = number.replace(NON_PHONE_CHARS_REGEX, "")
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$clean"))
        return startSafeIntent(
            intent,
            "dial",
            "Dialer ready: ${clean.ifEmpty { "Phone" }}",
            if (clean.isNotEmpty()) "$clean dialer mein khol diya hai." else "Phone dialer khol diya hai."
        )
    }

    fun composeSms(number: String, body: String): DeviceActionResult {
        val uri = Uri.parse("smsto:${Uri.encode(number)}")
        val intent = Intent(Intent.ACTION_SENDTO, uri).apply {
            putExtra("sms_body", body)
        }
        return startSafeIntent(intent, "sms", "Message composer ready", "SMS compose screen khol diya hai.")
    }

    fun webSearch(query: String): DeviceActionResult {
        val encoded = URLEncoder.encode(query, "UTF-8")
        return openUrl("https://www.google.com/search?q=$encoded", "Searching: $query")
    }

    fun openUrl(url: String, summary: String = "Opening link"): DeviceActionResult {
        val safeUrl = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl))
        return startSafeIntent(intent, "web", summary, "$summary.")
    }

    fun setAlarm(hour: Int, minute: Int, label: String = "Nova Alarm"): DeviceActionResult {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour.coerceIn(0, 23))
            putExtra(AlarmClock.EXTRA_MINUTES, minute.coerceIn(0, 59))
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
        }
        val formatted = String.format(Locale.getDefault(), "%02d:%02d", hour.coerceIn(0, 23), minute.coerceIn(0, 59))
        return startSafeIntent(intent, "alarm", "Alarm $formatted", "$formatted ka alarm set kar diya hai.")
    }

    fun setTimer(seconds: Int, label: String = "Nova Timer"): DeviceActionResult {
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, seconds.coerceAtLeast(1))
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
        }
        val mins = seconds / 60
        val labelTime = if (mins > 0) "$mins min" else "$seconds sec"
        return startSafeIntent(intent, "timer", "Timer $labelTime", "$labelTime ka timer laga diya hai.")
    }

    fun copyToClipboard(label: String, text: String) {
        val cm = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    fun shareText(title: String, text: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, text)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(intent, "Share via").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            appContext.startActivity(chooser)
        } catch (e: Exception) {
            Log.e(TAG, "Share failed", e)
        }
    }

    private fun parseAndSetAlarm(q: String): DeviceActionResult {
        val match = ALARM_TIME_REGEX.find(q)
        if (match == null) {
            return setAlarm(7, 0, "Nova Alarm")
        }
        var hour = match.groupValues[1].toIntOrNull() ?: 7
        val minute = match.groupValues[2].toIntOrNull() ?: 0
        val meridiem = match.groupValues[3]
        if (meridiem == "pm" && hour in 1..11) hour += 12
        if (meridiem == "am" && hour == 12) hour = 0
        return setAlarm(hour, minute, "Nova Alarm")
    }

    private fun parseAndSetTimer(q: String): DeviceActionResult {
        val num = TIMER_NUM_REGEX.find(q)?.groupValues?.get(1)?.toIntOrNull() ?: 5
        val seconds = when {
            q.contains("sec") -> num
            q.contains("hour") || q.contains("ghante") -> num * 3600
            else -> num * 60
        }
        return setTimer(seconds, "Nova Timer")
    }

    private fun tryEvaluateQuickMath(lowerInput: String): DeviceActionResult? {
        val candidate = lowerInput
            .replace(PURE_MATH_PREFIX_REGEX, "")
            .trim()
            .trimEnd('?', '=')
            .replace("×", "*")
            .replace("÷", "/")
            .trim()
        if (candidate.length < 3 || !PURE_MATH_BODY_REGEX.matches(candidate)) return null
        if (!candidate.any { it in "+-*/^%" } || !candidate.any { it.isDigit() }) return null
        val cleaned = candidate.replace(" ", "")
        return try {
            var pos = -1
            var ch = 0
            fun nextChar() { ch = if (++pos < cleaned.length) cleaned[pos].code else -1 }
            fun eat(target: Int): Boolean {
                if (ch == target) { nextChar(); return true }
                return false
            }
            lateinit var parseExpr: () -> Double
            lateinit var parseTerm: () -> Double
            lateinit var parseFactor: () -> Double

            parseFactor = {
                when {
                    eat('+'.code) -> parseFactor()
                    eat('-'.code) -> -parseFactor()
                    else -> {
                        var x: Double
                        val startPos = pos
                        if (eat('('.code)) {
                            x = parseExpr()
                            if (!eat(')'.code)) throw IllegalArgumentException("Unclosed (")
                        } else if (ch in '0'.code..'9'.code || ch == '.'.code) {
                            while (ch in '0'.code..'9'.code || ch == '.'.code) nextChar()
                            x = cleaned.substring(startPos, pos).toDouble()
                        } else {
                            throw IllegalArgumentException("Bad token")
                        }
                        if (eat('^'.code)) x = x.pow(parseFactor())
                        x
                    }
                }
            }
            parseTerm = {
                var x = parseFactor()
                while (true) {
                    x = when {
                        eat('*'.code) -> x * parseFactor()
                        eat('/'.code) -> x / parseFactor()
                        eat('%'.code) -> x % parseFactor()
                        else -> break
                    }
                }
                x
            }
            parseExpr = {
                var x = parseTerm()
                while (true) {
                    x = when {
                        eat('+'.code) -> x + parseTerm()
                        eat('-'.code) -> x - parseTerm()
                        else -> break
                    }
                }
                x
            }
            nextChar()
            val value = parseExpr()
            if (pos != cleaned.length || !value.isFinite()) return null
            val formatted = if (value == value.toLong().toDouble()) {
                value.toLong().toString()
            } else {
                String.format(Locale.US, "%.6f", value).trimEnd('0').trimEnd('.')
            }
            DeviceActionResult(
                success = true,
                actionType = "math",
                summary = "Instant Math · $formatted",
                spokenReply = "$candidate = $formatted"
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun getStorageAndRamStatus(): DeviceActionResult {
        val stat = StatFs(Environment.getDataDirectory().path)
        val totalGb = stat.totalBytes / (1024.0 * 1024.0 * 1024.0)
        val freeGb = stat.availableBytes / (1024.0 * 1024.0 * 1024.0)
        val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val mi = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(mi)
        val freeRamGb = mi.availMem / (1024.0 * 1024.0 * 1024.0)
        val totalRamGb = mi.totalMem / (1024.0 * 1024.0 * 1024.0)
        val summary = String.format(Locale.US, "Storage %.1f/%.1f GB free · RAM %.1f/%.1f GB free", freeGb, totalGb, freeRamGb, totalRamGb)
        return DeviceActionResult(
            success = true,
            actionType = "telemetry",
            summary = summary,
            spokenReply = String.format(
                Locale.US,
                "Phone storage: %.1f GB free (total %.1f GB). RAM: %.1f GB free (total %.1f GB).",
                freeGb, totalGb, freeRamGb, totalRamGb
            )
        )
    }

    private fun getNetworkDiagnostic(): DeviceActionResult {
        val net = NetworkStatusHelper.snapshot(appContext)
        val status = if (!net.isOnline) {
            "Abhi internet Offline hai. Phone actions, math, unit converter, aur Quick Tools bina internet chal rahe hain."
        } else {
            val kbpsText = if (net.downKbps > 0) " · Est. ${net.downKbps} kbps" else ""
            "Internet active hai (${net.transportLabel}$kbpsText).${if (net.isSlowConnection) " Slow connection detected — compact fast mode ON hai." else ""}"
        }
        return DeviceActionResult(
            success = net.isOnline,
            actionType = "network",
            summary = if (net.isOnline) net.transportLabel else "Offline",
            spokenReply = status
        )
    }

    private fun tryConvertUnits(lowerInput: String): DeviceActionResult? {
        val match = UNIT_CONVERT_REGEX.find(lowerInput) ?: return null
        val value = match.groupValues[1].toDoubleOrNull() ?: return null
        val from = normalizeUnit(match.groupValues[2])
        val to = normalizeUnit(match.groupValues[3])
        val result: Double = when (from to to) {
            "km" to "mi" -> value * 0.621371
            "mi" to "km" -> value / 0.621371
            "km" to "m" -> value * 1000.0
            "m" to "km" -> value / 1000.0
            "m" to "ft" -> value * 3.28084
            "ft" to "m" -> value / 3.28084
            "m" to "cm" -> value * 100.0
            "cm" to "m" -> value / 100.0
            "kg" to "lb" -> value * 2.20462
            "lb" to "kg" -> value / 2.20462
            "kg" to "g" -> value * 1000.0
            "g" to "kg" -> value / 1000.0
            "kg" to "oz" -> value * 35.274
            "oz" to "kg" -> value / 35.274
            "c" to "f" -> value * 9.0 / 5.0 + 32.0
            "f" to "c" -> (value - 32.0) * 5.0 / 9.0
            "c" to "k" -> value + 273.15
            "k" to "c" -> value - 273.15
            "gb" to "mb" -> value * 1024.0
            "mb" to "gb" -> value / 1024.0
            "tb" to "gb" -> value * 1024.0
            "gb" to "tb" -> value / 1024.0
            "mb" to "kb" -> value * 1024.0
            "kb" to "mb" -> value / 1024.0
            else -> return null
        }
        val outStr = String.format(Locale.US, "%.4f", result).trimEnd('0').trimEnd('.')
        val inStr = String.format(Locale.US, "%.4f", value).trimEnd('0').trimEnd('.')
        return DeviceActionResult(
            success = true,
            actionType = "convert",
            summary = "Instant Convert · $outStr ${to.uppercase()}",
            spokenReply = "$inStr ${from.uppercase()} = $outStr ${to.uppercase()}"
        )
    }

    private fun normalizeUnit(raw: String): String = when (raw) {
        "mile", "miles" -> "mi"
        "feet" -> "ft"
        "lbs" -> "lb"
        else -> raw
    }

    private fun startSafeIntent(
        intent: Intent,
        type: String,
        summary: String,
        spokenReply: String
    ): DeviceActionResult {
        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            appContext.startActivity(intent)
            DeviceActionResult(true, type, summary, spokenReply)
        } catch (e: Exception) {
            Log.e(TAG, "Could not launch intent for $type", e)
            DeviceActionResult(false, type, "Action unavailable", "Is device par yeh action available nahi hai.")
        }
    }
}
