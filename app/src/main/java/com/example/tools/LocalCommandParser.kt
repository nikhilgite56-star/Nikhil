package com.example.tools

import java.util.Calendar
import java.util.Locale

data class ParsedActionResult(
    val reply: String,
    val toolUsed: String?,
)

/**
 * Deterministic instant local command parser so every device action works
 * immediately on first install before the FunctionGemma model is downloaded.
 */
class LocalCommandParser(private val tools: JarvisTools) {

    fun execute(rawInput: String): ParsedActionResult {
        val input = rawInput.trim()
        if (input.isEmpty()) {
            return ParsedActionResult("Tell me a command and I'll handle it offline.", null)
        }
        val lower = input.lowercase(Locale.getDefault())

        // 1. Flashlight
        if (lower.contains("flashlight") || lower.contains("torch") || lower.contains("flash")) {
            val turnOn = when {
                lower.contains("off") || lower.contains("disable") || lower.contains("stop") || lower.contains("close") -> false
                lower.contains("on") || lower.contains("enable") || lower.contains("start") -> true
                else -> !tools.isTorchOn()
            }
            return ParsedActionResult(tools.toggleFlashlight(turnOn), "toggleFlashlight")
        }

        // 2. Battery status
        if (lower.contains("battery") || lower.contains("charge level") || lower.contains("power level")) {
            return ParsedActionResult(tools.getBatteryStatus(), "getBatteryStatus")
        }

        // 3. Notes: read vs save
        if (lower.contains("read note") || lower.contains("show note") || lower.contains("my notes") ||
            lower.contains("list note") || lower == "notes"
        ) {
            return ParsedActionResult(tools.readNotes(), "readNotes")
        }
        val saveNoteRegex = Regex("""(?:save|take|add|create|write)(?: a)?(?: quick)? note[:\s]+(.+)""", RegexOption.IGNORE_CASE)
        saveNoteRegex.find(input)?.let { match ->
            val noteText = match.groupValues[1].trim()
            return ParsedActionResult(tools.saveQuickNote(noteText), "saveQuickNote")
        }
        if (lower.startsWith("note ")) {
            return ParsedActionResult(tools.saveQuickNote(input.substring(5).trim()), "saveQuickNote")
        }

        // 4. Volume control
        if (lower.contains("volume") || lower.contains("mute") || lower.contains("unmute")) {
            return when {
                lower.contains("mute") && !lower.contains("unmute") ->
                    ParsedActionResult(tools.setVolume(0), "setVolume")
                lower.contains("max") || lower.contains("full") ->
                    ParsedActionResult(tools.setVolume(100), "setVolume")
                lower.contains("half") ->
                    ParsedActionResult(tools.setVolume(50), "setVolume")
                else -> {
                    val pct = Regex("""(\d{1,3})""").find(lower)?.groupValues?.get(1)?.toIntOrNull()
                        ?: if (lower.contains("up") || lower.contains("louder")) 75
                        else if (lower.contains("down") || lower.contains("quiet") || lower.contains("lower")) 25
                        else 50
                    ParsedActionResult(tools.setVolume(pct), "setVolume")
                }
            }
        }

        // 5. Timer
        if (lower.contains("timer")) {
            val seconds = parseDurationSeconds(lower) ?: 60
            val label = Regex("""(?:for|called|named|labeled)\s+([a-zA-Z ]+)$""")
                .find(input)?.groupValues?.get(1)
                ?.takeUnless { it.any(Char::isDigit) }?.trim() ?: "Jarvis Timer"
            return ParsedActionResult(tools.setTimer(seconds, label), "setTimer")
        }

        // 6. Alarm
        if (lower.contains("alarm") || lower.startsWith("wake me")) {
            val (hour, minute) = parseAlarmTime(lower)
            val label = Regex("""(?:labeled|called|named|for)\s+([a-zA-Z][a-zA-Z ]{1,24})$""")
                .find(input)?.groupValues?.get(1)
                ?.takeUnless {
                    val l = it.lowercase()
                    l.contains("am") || l.contains("pm") || l.contains("morning")
                }?.trim() ?: "Jarvis Alarm"
            return ParsedActionResult(tools.setAlarm(hour, minute, label), "setAlarm")
        }

        // 7. WhatsApp / SMS
        val msgRegex = Regex(
            """(?:send|message|text|whatsapp|sms)(?: a message| a text)?(?: to)?\s+([a-zA-Z0-9 .'-]+?)\s+(?:saying|that|:|-)\s+(.+)""",
            RegexOption.IGNORE_CASE,
        )
        msgRegex.find(input)?.let { match ->
            val contact = match.groupValues[1].trim()
            val body = match.groupValues[2].trim()
            return ParsedActionResult(tools.sendWhatsAppOrSms(contact, body), "sendWhatsAppOrSms")
        }

        // 8. Call contact
        val callRegex = Regex("""^(?:please\s+)?(?:call|dial|phone)\s+(.+)""", RegexOption.IGNORE_CASE)
        callRegex.find(input)?.let { match ->
            val contact = match.groupValues[1].trim()
            return ParsedActionResult(tools.callContact(contact), "callContact")
        }

        // 9. YouTube & Shorts
        if (lower.contains("youtube") || lower.contains("shorts")) {
            val openShorts = lower.contains("shorts") || lower.contains("@")
            val query = input
                .replace(Regex("""(?i)\b(open|search|play|on|for|show|youtube|shorts)\b"""), "")
                .replace(Regex("""\s+"""), " ")
                .trim()
            return ParsedActionResult(tools.openYouTube(query, openShorts), "openYouTube")
        }

        // 10. Open installed app
        val openRegex = Regex("""^(?:please\s+)?(?:open|launch|start)\s+(.+)""", RegexOption.IGNORE_CASE)
        openRegex.find(input)?.let { match ->
            val appName = match.groupValues[1].trim()
            return ParsedActionResult(tools.openApp(appName), "openApp")
        }

        // Friendly offline guidance fallback
        return ParsedActionResult(
            "I didn't match that offline command. Try “Flashlight on”, “Battery”, “Set alarm 7 AM”, “Save note …”, or load FunctionGemma in Settings.",
            null,
        )
    }

    private fun parseAlarmTime(lower: String): Pair<Int, Int> {
        val timeRegex = Regex("""(\d{1,2})(?::(\d{2}))?\s*(am|pm|a\.m\.|p\.m\.)?""")
        val match = timeRegex.find(lower)
        if (match != null) {
            var hour = match.groupValues[1].toIntOrNull() ?: 7
            val minute = match.groupValues[2].toIntOrNull() ?: 0
            val meridiem = match.groupValues[3].replace(".", "")
            if (meridiem == "pm" && hour in 1..11) hour += 12
            if (meridiem == "am" && hour == 12) hour = 0
            return hour.coerceIn(0, 23) to minute.coerceIn(0, 59)
        }
        val cal = Calendar.getInstance().apply { add(Calendar.HOUR_OF_DAY, 1) }
        return cal.get(Calendar.HOUR_OF_DAY) to 0
    }

    private fun parseDurationSeconds(lower: String): Int? {
        var total = 0
        Regex("""(\d+)\s*(?:hour|hours|hr|hrs|h)\b""").find(lower)?.let {
            total += (it.groupValues[1].toIntOrNull() ?: 0) * 3600
        }
        Regex("""(\d+)\s*(?:minute|minutes|min|mins|m)\b""").find(lower)?.let {
            total += (it.groupValues[1].toIntOrNull() ?: 0) * 60
        }
        Regex("""(\d+)\s*(?:second|seconds|sec|secs|s)\b""").find(lower)?.let {
            total += it.groupValues[1].toIntOrNull() ?: 0
        }
        if (total > 0) return total
        return Regex("""(\d+)""").find(lower)?.groupValues?.get(1)?.toIntOrNull()?.times(60)
    }
}
