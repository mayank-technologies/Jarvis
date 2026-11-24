package com.example.assistant

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.assistant.security.PermissionCategory
import com.example.assistant.security.PermissionUsageLogManager
import com.example.data.AriaDao
import com.example.data.ReminderEntity
import com.example.notification.AriaNotificationScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class MeetingInfo(
    val id: String,
    val title: String,
    val startTimeMillis: Long,
    val formattedTime: String,
    val minutesUntil: Long,
    val location: String = "",
    val notes: String = "",
    val source: String = "Calendar"
)

/**
 * MeetingBriefingManager:
 * Reads upcoming meetings from Android Calendar (`CalendarContract.Events` when `READ_CALENDAR`
 * is granted) combined with Room reminders (`AriaDao`), computes exact countdown remaining,
 * and supports both voice command ("Meeting briefing do") and automatic pre-meeting triggers.
 */
object MeetingBriefingManager {

    private const val TAG = "ARC_MEETING_BRIEFING"

    private val meetingKeywords = listOf(
        "meeting", "call", "sync", "standup", "interview", "zoom", "teams",
        "meet", "client", "review", "presentation", "demo", "appointment", "briefing"
    )

    fun isMeetingBriefingCommand(queryLower: String): Boolean {
        return queryLower.contains("meeting briefing") ||
            queryLower.contains("upcoming meeting") ||
            queryLower.contains("next meeting") ||
            queryLower.contains("agla meeting") ||
            queryLower.contains("agli meeting") ||
            queryLower.contains("meeting kab") ||
            queryLower.contains("aaj ki meeting") ||
            queryLower.contains("meetings today") ||
            queryLower.contains("schedule briefing")
    }

    fun hasCalendarPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALENDAR
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Collects upcoming meetings from Android Calendar (if READ_CALENDAR granted) + pending Room reminders.
     */
    suspend fun getUpcomingMeetings(
        context: Context,
        ariaDao: AriaDao,
        nowMillis: Long = System.currentTimeMillis(),
        windowMillis: Long = 12 * 3600_000L
    ): List<MeetingInfo> = withContext(Dispatchers.IO) {
        val calendarEvents = queryCalendarMeetings(context, nowMillis, windowMillis)
        val reminders = try {
            ariaDao.getAllReminders().first()
        } catch (_: Exception) {
            emptyList()
        }
        val reminderMeetings = extractMeetingsFromReminders(reminders, nowMillis, windowMillis)
        (calendarEvents + reminderMeetings)
            .distinctBy { "${it.title.lowercase(Locale.ROOT)}_${it.startTimeMillis / 60_000L}" }
            .sortedBy { it.startTimeMillis }
    }

    fun queryCalendarMeetings(
        context: Context,
        nowMillis: Long = System.currentTimeMillis(),
        windowMillis: Long = 12 * 3600_000L
    ): List<MeetingInfo> {
        if (!hasCalendarPermission(context)) return emptyList()

        val results = mutableListOf<MeetingInfo>()
        try {
            PermissionUsageLogManager.logUsage(
                context = context,
                category = PermissionCategory.CALENDAR,
                action = "Meeting Briefing Check",
                reason = "Checked upcoming calendar meetings for briefing",
                dedupeWindowMs = 60_000L
            )
            val projection = arrayOf(
                CalendarContract.Events._ID,
                CalendarContract.Events.TITLE,
                CalendarContract.Events.DTSTART,
                CalendarContract.Events.EVENT_LOCATION,
                CalendarContract.Events.DESCRIPTION
            )
            val endWindow = nowMillis + windowMillis
            val selection = "${CalendarContract.Events.DTSTART} >= ? AND ${CalendarContract.Events.DTSTART} <= ? AND ${CalendarContract.Events.DELETED} != 1"
            val selectionArgs = arrayOf(nowMillis.toString(), endWindow.toString())
            val sortOrder = "${CalendarContract.Events.DTSTART} ASC"

            context.contentResolver.query(
                CalendarContract.Events.CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                sortOrder
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(CalendarContract.Events._ID)
                val titleIdx = cursor.getColumnIndex(CalendarContract.Events.TITLE)
                val startIdx = cursor.getColumnIndex(CalendarContract.Events.DTSTART)
                val locIdx = cursor.getColumnIndex(CalendarContract.Events.EVENT_LOCATION)
                val descIdx = cursor.getColumnIndex(CalendarContract.Events.DESCRIPTION)
                val sdf = SimpleDateFormat("hh:mm a", Locale.getDefault())

                while (cursor.moveToNext()) {
                    val title = if (titleIdx >= 0) cursor.getString(titleIdx)?.trim().orEmpty() else ""
                    if (title.isBlank()) continue
                    val startMs = if (startIdx >= 0) cursor.getLong(startIdx) else continue
                    val minutesUntil = ((startMs - nowMillis) / 60_000L).coerceAtLeast(0L)
                    val idStr = if (idIdx >= 0) "cal_${cursor.getLong(idIdx)}" else "cal_${title.hashCode()}_$startMs"
                    val loc = if (locIdx >= 0) cursor.getString(locIdx)?.trim().orEmpty() else ""
                    val desc = if (descIdx >= 0) cursor.getString(descIdx)?.trim().orEmpty() else ""

                    results.add(
                        MeetingInfo(
                            id = idStr,
                            title = title,
                            startTimeMillis = startMs,
                            formattedTime = sdf.format(Date(startMs)),
                            minutesUntil = minutesUntil,
                            location = loc,
                            notes = desc.take(120),
                            source = "Calendar"
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "CalendarContract query failed: ${e.message}")
        }
        return results
    }

    /**
     * Converts upcoming Room reminders within [windowMillis] into MeetingInfo items so
     * briefings stay helpful even when Calendar permission is not granted.
     */
    fun extractMeetingsFromReminders(
        reminders: List<ReminderEntity>,
        nowMillis: Long = System.currentTimeMillis(),
        windowMillis: Long = 12 * 3600_000L
    ): List<MeetingInfo> {
        val sdf = SimpleDateFormat("hh:mm a", Locale.getDefault())
        return reminders.asSequence()
            .filter { !it.isCompleted }
            .mapNotNull { reminder ->
                val triggerMs = parseSameDayOrFutureTimeMillis(reminder.timeString, nowMillis)
                    ?: return@mapNotNull null
                val diffMs = triggerMs - nowMillis
                if (diffMs !in 0L..windowMillis) return@mapNotNull null

                val lowerTitle = reminder.title.lowercase(Locale.ROOT)
                val looksLikeMeeting = meetingKeywords.any { lowerTitle.contains(it) }
                if (!looksLikeMeeting && diffMs > 4 * 3600_000L) return@mapNotNull null

                MeetingInfo(
                    id = "rem_${reminder.id}",
                    title = reminder.title,
                    startTimeMillis = triggerMs,
                    formattedTime = sdf.format(Date(triggerMs)),
                    minutesUntil = (diffMs / 60_000L).coerceAtLeast(0L),
                    notes = reminder.recurrenceLabel,
                    source = "Reminder"
                )
            }
            .sortedBy { it.startTimeMillis }
            .toList()
    }

    private fun parseSameDayOrFutureTimeMillis(timeString: String, nowMillis: Long): Long? {
        val cleanTime = timeString
            .replace("Today", "", ignoreCase = true)
            .replace("Tomorrow", "", ignoreCase = true)
            .trim()
        val patterns = listOf("hh:mm a", "h:mm a", "hh:mma", "h:mma", "h a", "ha", "HH:mm", "H:mm")
        for (pattern in patterns) {
            try {
                val parsed = SimpleDateFormat(pattern, Locale.US).parse(cleanTime) ?: continue
                val parsedCal = Calendar.getInstance().apply { time = parsed }
                val targetCal = Calendar.getInstance().apply {
                    timeInMillis = nowMillis
                    set(Calendar.HOUR_OF_DAY, parsedCal.get(Calendar.HOUR_OF_DAY))
                    set(Calendar.MINUTE, parsedCal.get(Calendar.MINUTE))
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                if (timeString.contains("Tomorrow", ignoreCase = true)) {
                    targetCal.add(Calendar.DAY_OF_YEAR, 1)
                } else if (targetCal.timeInMillis < nowMillis) {
                    return null
                }
                return targetCal.timeInMillis
            } catch (_: Exception) {
            }
        }
        return null
    }

    /**
     * Generates spoken meeting briefing with title, scheduled time, countdown remaining,
     * and optional location & notes.
     */
    fun formatMeetingBriefingSpeech(
        meetings: List<MeetingInfo>,
        userName: String = "Boss",
        hasCalendarPermission: Boolean = true
    ): String {
        val displayName = userName.ifBlank { "Boss" }
        if (meetings.isEmpty()) {
            return if (!hasCalendarPermission) {
                "$displayName, agle 12 ghante me koi saved meeting reminder nahi hai. Google Calendar events ke liye Settings me Calendar permission allow karein."
            } else {
                "$displayName, agle 12 ghante me aapki koi upcoming meeting scheduled nahi hai."
            }
        }

        val next = meetings.first()
        val durationText = formatDurationUntil(next.minutesUntil)
        val locationPart = if (next.location.isNotBlank()) " Location: ${next.location}." else ""
        val notesPart = if (next.notes.isNotBlank()) " Notes: ${next.notes}." else ""
        val extraCount = if (meetings.size > 1) " Iske baad aaj ${meetings.size - 1} aur scheduled item(s) hain." else ""

        return "$displayName, aapki next meeting '${next.title}' hai, jo ${next.formattedTime} par ($durationText me) shuru hogi.$locationPart$notesPart$extraCount"
    }

    fun formatDurationUntil(minutesUntil: Long): String {
        return when {
            minutesUntil <= 1L -> "bas 1 minute"
            minutesUntil < 60L -> "$minutesUntil minute"
            else -> {
                val hrs = minutesUntil / 60L
                val mins = minutesUntil % 60L
                if (mins == 0L) "$hrs ghante" else "$hrs ghante $mins minute"
            }
        }
    }

    /**
     * Finds any upcoming meeting starting within [leadWindowMinutes] (default 10 mins)
     * for automatic pre-meeting voice briefing trigger.
     */
    fun findImminentMeeting(
        meetings: List<MeetingInfo>,
        leadWindowMinutes: Long = 10L
    ): MeetingInfo? {
        return meetings.firstOrNull { it.minutesUntil in 1L..leadWindowMinutes }
    }

    suspend fun generateVoiceBriefing(
        context: Context,
        ariaDao: AriaDao,
        userName: String = "Boss"
    ): String {
        val meetings = getUpcomingMeetings(context, ariaDao)
        return formatMeetingBriefingSpeech(
            meetings = meetings,
            userName = userName,
            hasCalendarPermission = hasCalendarPermission(context)
        )
    }
}
