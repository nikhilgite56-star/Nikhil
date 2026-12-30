package com.example.tools

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.provider.AlarmClock
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import com.example.data.JarvisRepository
import com.google.ai.edge.litertlm.Tool
import com.google.ai.edge.litertlm.ToolParam
import com.google.ai.edge.litertlm.ToolSet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import java.net.URLEncoder

/**
 * Play Store safe device action tools registered with LiteRT-LM FunctionGemma
 * and reused directly by the instant local fallback parser.
 */
class JarvisTools(
    private val context: Context,
    private val repository: JarvisRepository,
    private val onToolExecuted: (toolName: String) -> Unit = {},
    private val onOpenNotesRequested: () -> Unit = {},
) : ToolSet {

    @Volatile
    private var lastTorchState: Boolean = false

    fun isTorchOn(): Boolean = lastTorchState

    @Tool(description = "Turn the device flashlight torch on or off.")
    fun toggleFlashlight(
        @ToolParam(description = "True to turn the flashlight on, false to turn it off.")
        turnOn: Boolean,
    ): String {
        onToolExecuted("toggleFlashlight")
        return try {
            val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = cameraManager.cameraIdList.firstOrNull { id ->
                val chars = cameraManager.getCameraCharacteristics(id)
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val isBack = chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
                hasFlash && isBack
            } ?: cameraManager.cameraIdList.firstOrNull { id ->
                cameraManager.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return "No camera flash was found on this device."

            cameraManager.setTorchMode(cameraId, turnOn)
            lastTorchState = turnOn
            if (turnOn) "Flashlight turned on." else "Flashlight turned off."
        } catch (e: SecurityException) {
            "Camera permission is required to control the flashlight."
        } catch (e: Exception) {
            "Could not toggle flashlight: ${e.message ?: "hardware busy"}."
        }
    }

    @Tool(description = "Call a saved contact by name using the phone dialer.")
    fun callContact(
        @ToolParam(description = "The contact name to search and call, e.g. Mom or Rahul.")
        contactName: String,
    ): String {
        onToolExecuted("callContact")
        val cleaned = contactName.trim()
        if (cleaned.isEmpty()) return "Please specify a contact name to call."

        val hasReadContacts = ContextCompat.checkSelfPermission(
            context, Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasReadContacts) {
            return "Contacts permission is needed to find $cleaned. Grant it in Settings."
        }

        val match = findContactNumber(cleaned)
            ?: return "I couldn't find a saved contact matching $cleaned."

        val hasCallPhone = ContextCompat.checkSelfPermission(
            context, Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED

        return try {
            val action = if (hasCallPhone) Intent.ACTION_CALL else Intent.ACTION_DIAL
            val intent = Intent(action, Uri.parse("tel:${Uri.encode(match.second)}")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            if (hasCallPhone) {
                "Calling ${match.first}."
            } else {
                "Opening dialer for ${match.first}. Grant Phone permission for direct calls."
            }
        } catch (e: Exception) {
            "Unable to place call to ${match.first}."
        }
    }

    @Tool(description = "Open YouTube search results or a creator's Shorts channel.")
    fun openYouTube(
        @ToolParam(description = "Search query or creator @handle for YouTube.")
        query: String,
        @ToolParam(description = "True to open the creator's Shorts feed, false for normal search.")
        openShorts: Boolean,
    ): String {
        onToolExecuted("openYouTube")
        val cleaned = query.trim()
        val uri = if (openShorts && cleaned.isNotEmpty()) {
            val handle = if (cleaned.startsWith("@")) cleaned else "@${cleaned.replace("\\s+".toRegex(), "")}"
            Uri.parse("https://www.youtube.com/${Uri.encode(handle, "@")}/shorts")
        } else if (cleaned.isNotEmpty()) {
            val encoded = URLEncoder.encode(cleaned, "UTF-8")
            Uri.parse("https://www.youtube.com/results?search_query=$encoded")
        } else {
            Uri.parse("https://www.youtube.com/")
        }

        return try {
            val ytIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                setPackage("com.google.android.youtube")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (ytIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(ytIntent)
            } else {
                val browserIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(browserIntent)
            }
            when {
                openShorts && cleaned.isNotEmpty() -> "Opening YouTube Shorts for $cleaned."
                cleaned.isNotEmpty() -> "Searching YouTube for $cleaned."
                else -> "Opening YouTube."
            }
        } catch (e: Exception) {
            "Could not open YouTube right now."
        }
    }

    @Tool(description = "Launch an installed Android app by its display name.")
    fun openApp(
        @ToolParam(description = "Name of the app to open, e.g. Camera, Calculator, Spotify, WhatsApp.")
        appName: String,
    ): String {
        onToolExecuted("openApp")
        val target = appName.trim().lowercase()
        if (target.isEmpty()) return "Please tell me which app to open."

        return try {
            val pm = context.packageManager
            val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            val apps = pm.queryIntentActivities(launcherIntent, 0)
            val bestMatch = apps.firstOrNull { info ->
                info.loadLabel(pm).toString().lowercase() == target
            } ?: apps.firstOrNull { info ->
                info.loadLabel(pm).toString().lowercase().contains(target)
            } ?: apps.firstOrNull { info ->
                info.activityInfo.packageName.lowercase().contains(target)
            }

            if (bestMatch == null) {
                "I couldn't find an installed app named $appName."
            } else {
                val pkg = bestMatch.activityInfo.packageName
                val launch = pm.getLaunchIntentForPackage(pkg)?.apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                } ?: return "Found $appName, but it has no launch screen."
                val label = bestMatch.loadLabel(pm).toString()
                context.startActivity(launch)
                "Opening $label."
            }
        } catch (e: Exception) {
            "Could not open $appName."
        }
    }

    @Tool(description = "Set an alarm using the system clock app.")
    fun setAlarm(
        @ToolParam(description = "Hour in 24-hour format from 0 to 23.")
        hour: Int,
        @ToolParam(description = "Minute from 0 to 59.")
        minute: Int,
        @ToolParam(description = "Short label or reason for the alarm.")
        label: String,
    ): String {
        onToolExecuted("setAlarm")
        val safeHour = hour.coerceIn(0, 23)
        val safeMinute = minute.coerceIn(0, 59)
        val safeLabel = label.trim().ifEmpty { "Jarvis Alarm" }

        return try {
            val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, safeHour)
                putExtra(AlarmClock.EXTRA_MINUTES, safeMinute)
                putExtra(AlarmClock.EXTRA_MESSAGE, safeLabel)
                putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            val formatted = formatTime12h(safeHour, safeMinute)
            "Alarm set for $formatted."
        } catch (e: Exception) {
            "No clock app available to set an alarm."
        }
    }

    @Tool(description = "Start a countdown timer in seconds using the system clock app.")
    fun setTimer(
        @ToolParam(description = "Duration in seconds, must be greater than zero.")
        seconds: Int,
        @ToolParam(description = "Short label for the timer.")
        label: String,
    ): String {
        onToolExecuted("setTimer")
        val safeSeconds = seconds.coerceAtLeast(1)
        val safeLabel = label.trim().ifEmpty { "Jarvis Timer" }

        return try {
            val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                putExtra(AlarmClock.EXTRA_LENGTH, safeSeconds)
                putExtra(AlarmClock.EXTRA_MESSAGE, safeLabel)
                putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            val human = formatDuration(safeSeconds)
            "Timer started for $human."
        } catch (e: Exception) {
            "No clock app available to start a timer."
        }
    }

    @Tool(description = "Read the current battery percentage and charging status.")
    fun getBatteryStatus(): String {
        onToolExecuted("getBatteryStatus")
        return try {
            val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
            val level = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            val status = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_STATUS)
            val stateText = when (status) {
                BatteryManager.BATTERY_STATUS_CHARGING -> "and charging"
                BatteryManager.BATTERY_STATUS_FULL -> "and fully charged"
                BatteryManager.BATTERY_STATUS_DISCHARGING -> "on battery"
                else -> ""
            }
            if (level in 0..100) {
                "Battery is at $level% $stateText.".replace(" .", ".")
            } else {
                "Battery level is unavailable right now."
            }
        } catch (e: Exception) {
            "Unable to read battery status."
        }
    }

    @Tool(description = "Adjust media volume to a percentage from 0 to 100.")
    fun setVolume(
        @ToolParam(description = "Target media volume percent between 0 and 100.")
        percent: Int,
    ): String {
        onToolExecuted("setVolume")
        return try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val clamped = percent.coerceIn(0, 100)
            val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            val target = Math.round(maxVol * (clamped / 100f))
            am.setStreamVolume(AudioManager.STREAM_MUSIC, target, AudioManager.FLAG_SHOW_UI)
            "Media volume set to $clamped%."
        } catch (e: SecurityException) {
            "Do Not Disturb is blocking volume changes."
        } catch (e: Exception) {
            "Could not adjust media volume."
        }
    }

    @Tool(description = "Open WhatsApp or SMS with a pre-filled message for a saved contact.")
    fun sendWhatsAppOrSms(
        @ToolParam(description = "Recipient contact name.")
        contactName: String,
        @ToolParam(description = "Message body to pre-fill.")
        message: String,
    ): String {
        onToolExecuted("sendWhatsAppOrSms")
        val cleanedName = contactName.trim()
        val cleanedMessage = message.trim()
        if (cleanedName.isEmpty() || cleanedMessage.isEmpty()) {
            return "Please provide both a contact name and message."
        }

        val hasReadContacts = ContextCompat.checkSelfPermission(
            context, Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasReadContacts) {
            return "Contacts permission is needed to message $cleanedName. Grant it in Settings."
        }

        val match = findContactNumber(cleanedName)
            ?: return "I couldn't find a saved contact named $cleanedName."

        val digitsOnly = match.second.replace("[^0-9+]".toRegex(), "")
        val encodedMsg = URLEncoder.encode(cleanedMessage, "UTF-8")

        return try {
            val whatsappUri = Uri.parse("https://api.whatsapp.com/send?phone=${digitsOnly.removePrefix("+")}&text=$encodedMsg")
            val whatsappIntent = Intent(Intent.ACTION_VIEW, whatsappUri).apply {
                setPackage("com.whatsapp")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (whatsappIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(whatsappIntent)
                "Drafted a WhatsApp message to ${match.first}."
            } else {
                val smsIntent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(digitsOnly)}")).apply {
                    putExtra("sms_body", cleanedMessage)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(smsIntent)
                "Drafted an SMS to ${match.first}."
            }
        } catch (e: Exception) {
            "Could not open messaging app for ${match.first}."
        }
    }

    @Tool(description = "Save a quick note locally on the device.")
    fun saveQuickNote(
        @ToolParam(description = "The text content of the note to store.")
        text: String,
    ): String {
        onToolExecuted("saveQuickNote")
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return "Note text was empty, nothing saved."
        return runBlocking(Dispatchers.IO) {
            repository.addNote(cleaned)
            "Saved note: $cleaned"
        }
    }

    @Tool(description = "Read the user's most recent saved local notes.")
    fun readNotes(): String {
        onToolExecuted("readNotes")
        return runBlocking(Dispatchers.IO) {
            val notes = repository.getRecentNotes(5)
            onOpenNotesRequested()
            if (notes.isEmpty()) {
                "You don't have any saved notes yet."
            } else {
                val summary = notes.take(3).joinToString("; ") { it.text }
                if (notes.size == 1) {
                    "You have 1 note: $summary"
                } else {
                    "You have ${notes.size} recent notes: $summary"
                }
            }
        }
    }

    private fun findContactNumber(queryName: String): Pair<String, String>? {
        val resolver = context.contentResolver
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
        )
        val selection = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?"
        val args = arrayOf("%$queryName%")
        resolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            projection,
            selection,
            args,
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC",
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                if (nameIdx >= 0 && numIdx >= 0) {
                    val name = cursor.getString(nameIdx) ?: queryName
                    val number = cursor.getString(numIdx) ?: return null
                    return name to number
                }
            }
        }
        return null
    }

    private fun formatTime12h(hour24: Int, minute: Int): String {
        val period = if (hour24 < 12) "AM" else "PM"
        val h12 = when {
            hour24 == 0 -> 12
            hour24 > 12 -> hour24 - 12
            else -> hour24
        }
        return String.format("%d:%02d %s", h12, minute, period)
    }

    private fun formatDuration(totalSeconds: Int): String {
        val h = totalSeconds / 3600
        val m = (totalSeconds % 3600) / 60
        val s = totalSeconds % 60
        return buildString {
            if (h > 0) append("$h hr ")
            if (m > 0) append("$m min ")
            if (s > 0 || isEmpty()) append("$s sec")
        }.trim()
    }
}
