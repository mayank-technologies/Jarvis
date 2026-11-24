package com.example.notification

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object RecurrenceType {
    const val NONE = "NONE"
    const val DAILY = "DAILY"
    const val WEEKLY = "WEEKLY"
}

data class ParsedReminderRequest(
    val title: String,
    val timeString: String,
    val recurrenceType: String = RecurrenceType.NONE,
    val recurrenceDayOfWeek: Int = -1,
    val recurrenceLabel: String = ""
) {
    val isRecurring: Boolean
        get() = recurrenceType == RecurrenceType.DAILY || recurrenceType == RecurrenceType.WEEKLY
}

/**
 * Parses natural English & Hindi/Hinglish voice/text reminder commands including recurring schedules:
 * - "Roz subah 7 baje reminder lagao" -> DAILY at 07:00 AM
 * - "Daily 8 PM medicine reminder" -> DAILY at 08:00 PM ("Medicine")
 * - "Har Monday ko 6 PM gym reminder" -> WEEKLY (MONDAY) at 06:00 PM ("Gym")
 * - "Remind me to call Rahul at 5 PM" -> NONE at 05:00 PM ("Call Rahul")
 */
object RecurringReminderParser {

    private val dayKeywords: List<Pair<List<String>, Pair<Int, String>>> = listOf(
        listOf("monday", "somwar", "somvaar", "mon ") to (Calendar.MONDAY to "Every Monday"),
        listOf("tuesday", "mangalwar", "mangalvaar", "tue ") to (Calendar.TUESDAY to "Every Tuesday"),
        listOf("wednesday", "budhwar", "budhvaar", "wed ") to (Calendar.WEDNESDAY to "Every Wednesday"),
        listOf("thursday", "guruwar", "guruvaar", "veerwar", "thu ") to (Calendar.THURSDAY to "Every Thursday"),
        listOf("friday", "shukrawar", "shukravaar", "fri ") to (Calendar.FRIDAY to "Every Friday"),
        listOf("saturday", "shaniwar", "shanivaar", "sat ") to (Calendar.SATURDAY to "Every Saturday"),
        listOf("sunday", "raviwar", "ravivaar", "itwaar", "sun ") to (Calendar.SUNDAY to "Every Sunday")
    )

    fun dayLabelFor(dayOfWeek: Int): String = when (dayOfWeek) {
        Calendar.MONDAY -> "Every Monday"
        Calendar.TUESDAY -> "Every Tuesday"
        Calendar.WEDNESDAY -> "Every Wednesday"
        Calendar.THURSDAY -> "Every Thursday"
        Calendar.FRIDAY -> "Every Friday"
        Calendar.SATURDAY -> "Every Saturday"
        Calendar.SUNDAY -> "Every Sunday"
        else -> "Weekly"
    }

    fun buildRecurrenceLabel(recurrenceType: String, recurrenceDayOfWeek: Int): String = when (recurrenceType) {
        RecurrenceType.DAILY -> "Daily"
        RecurrenceType.WEEKLY -> dayLabelFor(recurrenceDayOfWeek)
        else -> ""
    }

    fun parse(rawQuery: String, nowMillis: Long = System.currentTimeMillis()): ParsedReminderRequest {
        val lower = rawQuery.lowercase(Locale.ROOT).trim()
        var working = rawQuery.trim()

        // 1. Detect Weekly recurrence first ("har Monday", "every Friday", etc.)
        var recurrenceType = RecurrenceType.NONE
        var recurrenceDayOfWeek = -1
        var recurrenceLabel = ""

        val paddedLower = " $lower "
        val hasWeeklyPrefix = lower.contains("har ") || lower.contains("every ") || lower.contains("weekly")
        for ((tokens, dayMeta) in dayKeywords) {
            if (tokens.any { paddedLower.contains(it) }) {
                if (hasWeeklyPrefix || lower.contains("ko ")) {
                    recurrenceType = RecurrenceType.WEEKLY
                    recurrenceDayOfWeek = dayMeta.first
                    recurrenceLabel = dayMeta.second
                }
                tokens.forEach { tok ->
                    working = working.replace(Regex("(?i)\\b${Regex.escape(tok.trim())}\\b"), " ")
                }
                break
            }
        }

        // 2. Detect Daily recurrence ("roz", "roj", "daily", "every day", "everyday")
        if (recurrenceType == RecurrenceType.NONE && (
                lower.contains("roz") ||
                    lower.contains("roj") ||
                    lower.contains("daily") ||
                    lower.contains("every day") ||
                    lower.contains("everyday") ||
                    lower.contains("pratidin")
                )
        ) {
            recurrenceType = RecurrenceType.DAILY
            recurrenceLabel = "Daily"
        }

        // 3. Extract time (English AM/PM, 24h HH:mm, or Hindi "subah/shaam/raat/dopahar X baje")
        var extractedTime = ""
        val amPmRegex = Regex("(?i)\\b(?:at\\s+|by\\s+|ko\\s+)?([0-1]?[0-9])(?::([0-5][0-9]))?\\s*(am|pm)\\b")
        val amPmMatch = amPmRegex.find(working)
        if (amPmMatch != null) {
            val hour = amPmMatch.groupValues[1].toIntOrNull()?.coerceIn(1, 12) ?: 9
            val min = amPmMatch.groupValues[2].toIntOrNull() ?: 0
            val period = amPmMatch.groupValues[3].uppercase(Locale.ROOT)
            extractedTime = String.format(Locale.US, "%02d:%02d %s", hour, min, period)
            working = working.replace(amPmMatch.value, " ")
        } else {
            // Hindi time pattern: "(subah|shaam|raat|dopahar)? <hour>(:<min>)? baje"
            val hindiTimeRegex = Regex("(?i)\\b(?:(subah|morning|shaam|sham|evening|raat|night|dopahar|afternoon)\\s+)?([0-2]?[0-9])(?::([0-5][0-9]))?\\s*(?:baje|bje)\\b")
            val hindiMatch = hindiTimeRegex.find(working)
            if (hindiMatch != null) {
                val periodWord = hindiMatch.groupValues[1].lowercase(Locale.ROOT)
                var hour = hindiMatch.groupValues[2].toIntOrNull() ?: 8
                val min = hindiMatch.groupValues[3].toIntOrNull() ?: 0
                val period = when {
                    periodWord in listOf("shaam", "sham", "evening", "raat", "night") -> {
                        if (hour > 12) hour -= 12
                        if (hour == 0) hour = 12
                        "PM"
                    }
                    periodWord in listOf("dopahar", "afternoon") -> {
                        if (hour in 1..5) "PM" else if (hour == 12) "PM" else "AM"
                    }
                    periodWord in listOf("subah", "morning") -> {
                        if (hour == 12) "AM" else if (hour > 12) { hour -= 12; "PM" } else "AM"
                    }
                    hour >= 13 -> {
                        hour -= 12
                        "PM"
                    }
                    hour == 12 -> "PM"
                    hour == 0 -> {
                        hour = 12
                        "AM"
                    }
                    else -> "AM"
                }
                extractedTime = String.format(Locale.US, "%02d:%02d %s", hour.coerceIn(1, 12), min, period)
                working = working.replace(hindiMatch.value, " ")
            } else {
                // 24h HH:mm pattern
                val h24Regex = Regex("(?i)\\b(?:at\\s+|by\\s+)?([01]?[0-9]|2[0-3]):([0-5][0-9])\\b")
                val h24Match = h24Regex.find(working)
                if (h24Match != null) {
                    val h24 = h24Match.groupValues[1].toIntOrNull() ?: 9
                    val min = h24Match.groupValues[2].toIntOrNull() ?: 0
                    val cal = Calendar.getInstance().apply {
                        set(Calendar.HOUR_OF_DAY, h24)
                        set(Calendar.MINUTE, min)
                    }
                    extractedTime = SimpleDateFormat("hh:mm a", Locale.US).format(cal.time)
                    working = working.replace(h24Match.value, " ")
                }
            }
        }

        val finalTime = if (extractedTime.isNotBlank()) {
            extractedTime
        } else {
            SimpleDateFormat("hh:mm a", Locale.US).format(Date(nowMillis + 3_600_000L))
        }

        // 4. Clean title by stripping filler command & recurrence words
        var cleanTitle = working
            .replace(Regex("(?i)\\b(remind me to|remind me|set a reminder for|set a reminder to|set reminder for|set reminder to|set reminder|add reminder|reminder lagao|reminder set karo|reminder laga do|yaad dilana ki|yaad dilana|reminder|every day|everyday|daily|pratidin|har|every|roz|roj|subah|morning|shaam|sham|evening|raat|night|dopahar|afternoon|ko|ka|ki|ke|at|by|for|to|lagao|laga do|set karo|karo|weekly)\\b"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trim(',', '.', ':', '-')
            .trim()

        if (cleanTitle.isBlank()) {
            cleanTitle = when (recurrenceType) {
                RecurrenceType.DAILY -> "Daily Routine"
                RecurrenceType.WEEKLY -> "Weekly Task"
                else -> "Important Task"
            }
        } else {
            cleanTitle = cleanTitle.replaceFirstChar {
                if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString()
            }
        }

        return ParsedReminderRequest(
            title = cleanTitle,
            timeString = finalTime,
            recurrenceType = recurrenceType,
            recurrenceDayOfWeek = recurrenceDayOfWeek,
            recurrenceLabel = recurrenceLabel
        )
    }

    /**
     * Computes exact next trigger timestamp in milliseconds strictly after [nowMillis],
     * honoring DAILY and WEEKLY day-of-week recurrence rules.
     */
    fun computeNextTriggerMillis(
        timeString: String,
        recurrenceType: String,
        recurrenceDayOfWeek: Int,
        nowMillis: Long = System.currentTimeMillis(),
        forceNextCycle: Boolean = false
    ): Long {
        val baseMillis = AriaNotificationScheduler.parseTimeToMillis(timeString, nowMillis)
        val cal = Calendar.getInstance().apply { timeInMillis = baseMillis }

        when (recurrenceType) {
            RecurrenceType.DAILY -> {
                if (forceNextCycle) {
                    cal.add(Calendar.DAY_OF_YEAR, 1)
                    while (cal.timeInMillis <= nowMillis) {
                        cal.add(Calendar.DAY_OF_YEAR, 1)
                    }
                }
                return cal.timeInMillis
            }
            RecurrenceType.WEEKLY -> {
                if (recurrenceDayOfWeek in Calendar.SUNDAY..Calendar.SATURDAY) {
                    if (forceNextCycle) {
                        cal.add(Calendar.DAY_OF_YEAR, 1)
                    }
                    var guard = 0
                    while ((cal.get(Calendar.DAY_OF_WEEK) != recurrenceDayOfWeek || cal.timeInMillis <= nowMillis) && guard < 14) {
                        cal.add(Calendar.DAY_OF_YEAR, 1)
                        guard++
                    }
                } else if (forceNextCycle) {
                    cal.add(Calendar.DAY_OF_YEAR, 7)
                }
                return cal.timeInMillis
            }
            else -> return baseMillis
        }
    }
}
