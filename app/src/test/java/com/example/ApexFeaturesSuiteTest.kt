package com.example

import android.Manifest
import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.assistant.AppCloseBestEffortHandler
import com.example.assistant.AriaCommandProcessor
import com.example.assistant.AriaCommandResult
import com.example.assistant.ClipboardContentType
import com.example.assistant.ClipboardContextHandler
import com.example.assistant.MeetingBriefingManager
import com.example.assistant.MeetingInfo
import com.example.assistant.accessibility.AriaAccessibilityGestureService
import com.example.assistant.battery.AriaBatterySaverManager
import com.example.data.AriaDatabase
import com.example.data.ReminderEntity
import com.example.geminilive.BargeInVadDetector
import com.example.geminilive.GeminiLiveVoiceManager
import com.example.notification.RecurrenceType
import com.example.notification.RecurringReminderParser
import com.example.speech.AriaSpeechEngine
import com.example.speech.WakeWordState
import com.example.ui.AriaViewModel
import com.example.ui.screens.RemindersScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.VoiceHudScreen
import com.example.ui.theme.AriaTheme
import com.example.ui.theme.DarkArcColors
import com.example.ui.theme.LightArcColors
import com.example.ui.theme.ThemePreferencesManager
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ApexFeaturesSuiteTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var application: Application
    private lateinit var inMemoryDb: AriaDatabase

    @Before
    fun setUp() {
        application = ApplicationProvider.getApplicationContext()
        application.getSharedPreferences("aria_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        AriaBatterySaverManager.setManualOverride(true, application)
        Shadows.shadowOf(application).grantPermissions(Manifest.permission.RECORD_AUDIO)
        inMemoryDb = Room.inMemoryDatabaseBuilder(application, AriaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        inMemoryDb.close()
    }

    // -------------------------------------------------------------------------
    // FEATURE 1: BARGE-IN (Interrupt while ARC speaking)
    // -------------------------------------------------------------------------
    @Test
    fun `barge-in VAD ignores noise or single spikes and triggers only on sustained speech while speaking`() {
        val vad = BargeInVadDetector(
            rmsThreshold = 2000.0,
            requiredConsecutiveFrames = 3,
            cooldownMs = 900L
        )

        // Never triggers when assistant is silent
        assertFalse(vad.onAudioFrameRms(4500.0, isAssistantSpeaking = false, nowMs = 1000L))
        assertFalse(vad.onAudioFrameRms(4500.0, isAssistantSpeaking = false, nowMs = 1020L))
        assertFalse(vad.onAudioFrameRms(4500.0, isAssistantSpeaking = false, nowMs = 1040L))

        // Low ambient noise while assistant speaks does NOT trigger
        assertFalse(vad.onAudioFrameRms(850.0, isAssistantSpeaking = true, nowMs = 2000L))
        assertFalse(vad.onAudioFrameRms(1400.0, isAssistantSpeaking = true, nowMs = 2020L))

        // Single brief loud spike resets on next quiet frame (debounces background claps)
        assertFalse(vad.onAudioFrameRms(3200.0, isAssistantSpeaking = true, nowMs = 2040L))
        assertFalse(vad.onAudioFrameRms(400.0, isAssistantSpeaking = true, nowMs = 2060L))

        // 3 consecutive sustained voice frames trigger barge-in
        assertFalse(vad.onAudioFrameRms(2400.0, isAssistantSpeaking = true, nowMs = 3000L))
        assertFalse(vad.onAudioFrameRms(2650.0, isAssistantSpeaking = true, nowMs = 3020L))
        assertTrue(vad.onAudioFrameRms(2900.0, isAssistantSpeaking = true, nowMs = 3040L))

        // Cooldown suppresses duplicate triggers within 900ms
        assertFalse(vad.onAudioFrameRms(3100.0, isAssistantSpeaking = true, nowMs = 3100L))
        assertFalse(vad.onAudioFrameRms(3100.0, isAssistantSpeaking = true, nowMs = 3120L))
        assertFalse(vad.onAudioFrameRms(3100.0, isAssistantSpeaking = true, nowMs = 3140L))

        // Triggers again after cooldown expires
        assertFalse(vad.onAudioFrameRms(2600.0, isAssistantSpeaking = true, nowMs = 4000L))
        assertFalse(vad.onAudioFrameRms(2700.0, isAssistantSpeaking = true, nowMs = 4020L))
        assertTrue(vad.onAudioFrameRms(2800.0, isAssistantSpeaking = true, nowMs = 4040L))

        // PCM16 RMS helper sanity check (constant 3000 amplitude -> ~3000.0 RMS)
        val pcm = ByteArray(20)
        for (i in pcm.indices step 2) {
            val s: Short = 3000
            pcm[i] = (s.toInt() and 0xFF).toByte()
            pcm[i + 1] = ((s.toInt() shr 8) and 0xFF).toByte()
        }
        assertEquals(3000.0, BargeInVadDetector.computePcm16Rms(pcm), 1.0)
    }

    @Test
    fun `GeminiLiveVoiceManager barge-in callback fires when speaking and stops playback`() {
        val live = GeminiLiveVoiceManager(application)
        var detectedReason: String? = null
        live.setOnBargeInDetectedListener { detectedReason = it }

        live.triggerBargeInInterrupt("user_voice_detected")
        assertEquals("user_voice_detected", detectedReason)
        live.stopLiveSession()
    }

    // -------------------------------------------------------------------------
    // FEATURE 2: MIC ON / MUTED TOGGLE
    // -------------------------------------------------------------------------
    @Test
    fun `mic mute persists across restarts suppresses wake word and stays independent of speaker mute`() {
        val speech = AriaSpeechEngine(application)
        val live = GeminiLiveVoiceManager(application)

        assertFalse(speech.isMicMuted.value)
        assertFalse(live.isMicMuted.value)

        // Mute mic -> wake word turns OFF, command listening aborts with MIC_MUTED
        speech.setWakeWordModeEnabled(true)
        speech.setMicMuted(true)
        live.setMicMuted(true)

        assertTrue(speech.isMicMuted.value)
        assertFalse(speech.isMuted.value) // speaker output mute unaffected
        assertEquals(WakeWordState.OFF, speech.wakeWordState.value)

        // Trying to re-enable wake word while mic is muted keeps wake word OFF
        speech.setWakeWordModeEnabled(true)
        assertEquals(WakeWordState.OFF, speech.wakeWordState.value)

        var recordedCallback = "UNSET"
        speech.startListening { recordedCallback = it }
        assertEquals("", recordedCallback)
        assertEquals("MIC_MUTED", speech.lastSpeechError.value?.codeName)

        speech.destroy()
        live.stopLiveSession()

        // Fresh instances simulate restart -> mic mute remains persisted
        val restartedSpeech = AriaSpeechEngine(application)
        val restartedLive = GeminiLiveVoiceManager(application)
        assertTrue(restartedSpeech.isMicMuted.value)
        assertTrue(restartedLive.isMicMuted.value)

        // Unmute restores ready state
        restartedSpeech.setMicMuted(false)
        assertFalse(restartedSpeech.isMicMuted.value)
        restartedSpeech.destroy()
        restartedLive.stopLiveSession()
    }

    @Test
    fun `VoiceHudScreen displays mic mute toggle button and switches MIC ON to MUTED on tap`() {
        val viewModel = AriaViewModel(application)
        composeTestRule.setContent {
            AriaTheme {
                VoiceHudScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("hud_mic_mute_button").assertIsDisplayed()
        composeTestRule.onNodeWithText("MIC ON").assertIsDisplayed()

        composeTestRule.onNodeWithTag("hud_mic_mute_button").performClick()
        composeTestRule.waitForIdle()

        assertTrue(viewModel.isMicMuted.value)
        composeTestRule.onNodeWithText("MUTED").assertIsDisplayed()
    }

    // -------------------------------------------------------------------------
    // FEATURE 3: CLIPBOARD CONTEXT ANALYSIS
    // -------------------------------------------------------------------------
    @Test
    fun `clipboard analyzer classifies URL address email phone sensitive secrets and routes voice command`() = runTest {
        val empty = ClipboardContextHandler.analyzeClipboardText("   ")
        assertEquals(ClipboardContentType.EMPTY, empty.contentType)

        val url = ClipboardContextHandler.analyzeClipboardText("https://developer.android.com/jetpack")
        assertEquals(ClipboardContentType.URL, url.contentType)
        assertEquals("https://developer.android.com/jetpack", url.suggestedUrl)

        val address = ClipboardContextHandler.analyzeClipboardText("42 MG Road, Sector 18, Noida 201301")
        assertEquals(ClipboardContentType.ADDRESS, address.contentType)
        assertTrue(address.spokenResponse.contains("Google Maps", ignoreCase = true))
        assertTrue(address.suggestedUrl?.startsWith("https://www.google.com/maps/dir/") == true)

        val email = ClipboardContextHandler.analyzeClipboardText("aarav.sharma@example.com")
        assertEquals(ClipboardContentType.EMAIL, email.contentType)

        val phone = ClipboardContextHandler.analyzeClipboardText("+91 9876543210")
        assertEquals(ClipboardContentType.PHONE, phone.contentType)

        // Sensitive OTP/API key must NEVER be echoed back
        val otp = ClipboardContextHandler.analyzeClipboardText("Your bank OTP is 492817 for login")
        assertEquals(ClipboardContentType.SENSITIVE_OTP_OR_KEY, otp.contentType)
        assertFalse(otp.spokenResponse.contains("492817"))

        val apiKey = ClipboardContextHandler.analyzeClipboardText("AIzaSyDummyKeyValue1234567890ABCDEF")
        assertEquals(ClipboardContentType.SENSITIVE_OTP_OR_KEY, apiKey.contentType)
        assertFalse(apiKey.spokenResponse.contains("AIzaSyDummyKeyValue"))

        // Plain text summary
        val note = ClipboardContextHandler.analyzeClipboardText("Prepare sprint demo slides before lunch")
        assertEquals(ClipboardContentType.TEXT, note.contentType)
        assertTrue(note.spokenResponse.contains("6 words"))

        // Voice command routing via AriaCommandProcessor
        val processor = AriaCommandProcessor(application, inMemoryDb.ariaDao())
        val cmdRes = processor.processCommand("Clipboard check karo", "Boss")
        assertTrue(cmdRes is AriaCommandResult.TextResponse)
        assertEquals("CLIPBOARD_ANALYSIS", (cmdRes as AriaCommandResult.TextResponse).category)
    }

    // -------------------------------------------------------------------------
    // FEATURE 4: MEETING BRIEFING
    // -------------------------------------------------------------------------
    @Test
    fun `meeting briefing extracts reminder meetings formats countdown and detects imminent trigger`() = runTest {
        val baseCal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 10)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val nowMs = baseCal.timeInMillis

        val reminders = listOf(
            ReminderEntity(
                id = 1L,
                title = "Product Sync Meeting",
                timeString = "10:45 AM",
                isCompleted = false,
                recurrenceType = RecurrenceType.DAILY,
                recurrenceLabel = "Daily"
            ),
            ReminderEntity(
                id = 2L,
                title = "Completed Call",
                timeString = "10:15 AM",
                isCompleted = true
            )
        )

        val extracted = MeetingBriefingManager.extractMeetingsFromReminders(reminders, nowMillis = nowMs)
        assertEquals(1, extracted.size)
        assertEquals("Product Sync Meeting", extracted.first().title)
        assertEquals(45L, extracted.first().minutesUntil)

        val speech = MeetingBriefingManager.formatMeetingBriefingSpeech(
            meetings = extracted + MeetingInfo(
                id = "cal_9",
                title = "Design Review",
                startTimeMillis = nowMs + 7200_000L,
                formattedTime = "12:00 PM",
                minutesUntil = 120L,
                location = "Room 3B"
            ),
            userName = "Aarav",
            hasCalendarPermission = true
        )
        assertTrue(speech.contains("Product Sync Meeting"))
        assertTrue(speech.contains("45 minute"))
        assertTrue(speech.contains("Aarav"))

        // Pre-meeting trigger detects 1..10 minute window
        val imminent = MeetingBriefingManager.findImminentMeeting(
            listOf(
                MeetingInfo("m1", "Client Standup", nowMs + 300_000L, "10:05 AM", 5L),
                MeetingInfo("m2", "Later Call", nowMs + 3600_000L, "11:00 AM", 60L)
            )
        )
        assertNotNull(imminent)
        assertEquals("m1", imminent?.id)

        val noneImminent = MeetingBriefingManager.findImminentMeeting(
            listOf(MeetingInfo("m2", "Later Call", nowMs + 3600_000L, "11:00 AM", 60L))
        )
        assertNull(noneImminent)

        val processor = AriaCommandProcessor(application, inMemoryDb.ariaDao())
        val cmdRes = processor.processCommand("Meeting briefing do", "Boss")
        assertTrue(cmdRes is AriaCommandResult.TextResponse)
        assertEquals("MEETING_BRIEFING", (cmdRes as AriaCommandResult.TextResponse).category)
    }

    // -------------------------------------------------------------------------
    // FEATURE 5: YOUTUBE SKIP-AD
    // -------------------------------------------------------------------------
    @Test
    fun `YouTube skip-ad detector matches clickable skip buttons ignores countdowns and handles unavailable path`() = runTest {
        assertTrue(AriaAccessibilityGestureService.isYouTubeSkipAdNode("Skip Ad", null, null))
        assertTrue(AriaAccessibilityGestureService.isYouTubeSkipAdNode("Skip", null, "com.google.android.youtube:id/skip_ad_button"))
        assertTrue(AriaAccessibilityGestureService.isYouTubeSkipAdNode(null, "Skip Ads", null))

        // Countdown label must NOT be treated as clickable skip button
        assertFalse(AriaAccessibilityGestureService.isYouTubeSkipAdNode("Skip in 3s", null, "com.google.android.youtube:id/skip_ad_button"))
        assertFalse(AriaAccessibilityGestureService.isYouTubeSkipAdNode("You can skip ad in 5", null, null))
        assertFalse(AriaAccessibilityGestureService.isYouTubeSkipAdNode("Subscribe", null, null))

        assertTrue(AriaAccessibilityGestureService.hasAdCountdownTimer(listOf("Sponsored", "Skip in 4s")))
        assertFalse(AriaAccessibilityGestureService.hasAdCountdownTimer(listOf("Play", "Pause", "Next")))

        // Command routing returns Accessibility guidance or fallback message cleanly without crashing
        val processor = AriaCommandProcessor(application, inMemoryDb.ariaDao())
        val cmdRes = processor.processCommand("Ad skip karo", "Boss")
        assertTrue(cmdRes is AriaCommandResult.TextResponse)
        assertEquals("YOUTUBE_SKIP_AD", (cmdRes as AriaCommandResult.TextResponse).category)
    }

    // -------------------------------------------------------------------------
    // FEATURE 6: RECURRING REMINDERS + ROOM MIGRATION + COMPOSE UI
    // -------------------------------------------------------------------------
    @Test
    fun `recurring reminder parser handles Hinglish Daily and Weekly patterns and computes next trigger`() {
        val roz = RecurringReminderParser.parse("Roz subah 7 baje reminder lagao")
        assertEquals(RecurrenceType.DAILY, roz.recurrenceType)
        assertEquals("07:00 AM", roz.timeString)
        assertEquals("Daily", roz.recurrenceLabel)

        val dailyMed = RecurringReminderParser.parse("Daily 8 PM medicine reminder")
        assertEquals(RecurrenceType.DAILY, dailyMed.recurrenceType)
        assertEquals("08:00 PM", dailyMed.timeString)
        assertTrue(dailyMed.title.contains("Medicine", ignoreCase = true))

        val weeklyGym = RecurringReminderParser.parse("Har Monday ko 6 PM gym reminder")
        assertEquals(RecurrenceType.WEEKLY, weeklyGym.recurrenceType)
        assertEquals(Calendar.MONDAY, weeklyGym.recurrenceDayOfWeek)
        assertEquals("Every Monday", weeklyGym.recurrenceLabel)
        assertEquals("06:00 PM", weeklyGym.timeString)
        assertTrue(weeklyGym.title.contains("Gym", ignoreCase = true))

        // Verify next trigger strictly advances in the future
        val fixedNow = Calendar.getInstance().apply {
            set(2026, Calendar.JANUARY, 5, 7, 5, 0) // Monday 7:05 AM
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val nextDaily = RecurringReminderParser.computeNextTriggerMillis(
            timeString = "07:00 AM",
            recurrenceType = RecurrenceType.DAILY,
            recurrenceDayOfWeek = -1,
            nowMillis = fixedNow,
            forceNextCycle = true
        )
        assertTrue(nextDaily > fixedNow)
        val nextDailyCal = Calendar.getInstance().apply { timeInMillis = nextDaily }
        assertEquals(6, nextDailyCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(7, nextDailyCal.get(Calendar.HOUR_OF_DAY))

        val nextWeekly = RecurringReminderParser.computeNextTriggerMillis(
            timeString = "06:00 PM",
            recurrenceType = RecurrenceType.WEEKLY,
            recurrenceDayOfWeek = Calendar.MONDAY,
            nowMillis = fixedNow,
            forceNextCycle = true
        )
        assertTrue(nextWeekly > fixedNow)
        val nextWeeklyCal = Calendar.getInstance().apply { timeInMillis = nextWeekly }
        assertEquals(Calendar.MONDAY, nextWeeklyCal.get(Calendar.DAY_OF_WEEK))
    }

    @Test
    fun `RemindersScreen creates recurring reminder edits title via dialog and deletes cleanly`() {
        val viewModel = AriaViewModel(application)
        composeTestRule.setContent {
            AriaTheme {
                RemindersScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        // Select Daily recurrence + input title & time + Save
        composeTestRule.onNodeWithTag("add_recurrence_daily").performClick()
        composeTestRule.onNodeWithTag("add_reminder_input").performTextInput("Morning Vitamin")
        composeTestRule.onNodeWithTag("add_reminder_time_input").performTextInput("08:00 AM")
        composeTestRule.onNodeWithTag("save_reminder_button").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5000L) {
            viewModel.reminders.value.any { it.title == "Morning Vitamin" }
        }
        composeTestRule.waitForIdle()

        val saved = viewModel.reminders.value.first { it.title == "Morning Vitamin" }
        assertEquals(RecurrenceType.DAILY, saved.recurrenceType)
        composeTestRule.onNodeWithTag("reminder_recurrence_badge_${saved.id}").assertIsDisplayed()

        // Edit via dialog
        composeTestRule.onNodeWithTag("edit_reminder_button_${saved.id}").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("edit_reminder_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("edit_reminder_title_input").performTextClearance()
        composeTestRule.onNodeWithTag("edit_reminder_title_input").performTextInput("Night Vitamin")
        composeTestRule.onNodeWithTag("confirm_edit_reminder_button").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5000L) {
            viewModel.reminders.value.any { it.id == saved.id && it.title == "Night Vitamin" }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Night Vitamin").assertIsDisplayed()

        // Delete cleanly
        composeTestRule.onNodeWithTag("delete_reminder_button_${saved.id}").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5000L) {
            viewModel.reminders.value.none { it.id == saved.id }
        }
    }

    // -------------------------------------------------------------------------
    // FEATURE 7: CLOSE APPS (BEST-EFFORT + OS RESTRICTION NOTICE)
    // -------------------------------------------------------------------------
    @Test
    fun `app close handler respects Android OS restriction and never hijacks close youtube or browser`() = runTest {
        assertTrue(AppCloseBestEffortHandler.isBulkCloseAppsCommand("background apps band karo"))
        assertTrue(AppCloseBestEffortHandler.isBulkCloseAppsCommand("recent apps clear karo"))

        assertTrue(AppCloseBestEffortHandler.isSingleAppCloseCommand("Instagram close karo"))
        assertEquals("instagram", AppCloseBestEffortHandler.extractTargetAppNameToClose("Instagram close karo"))

        // Hardware & in-app browser controls must NOT be hijacked by OS force-stop helper
        assertFalse(AppCloseBestEffortHandler.isSingleAppCloseCommand("close browser"))
        assertFalse(AppCloseBestEffortHandler.isSingleAppCloseCommand("torch band karo"))
        assertFalse(AppCloseBestEffortHandler.isSingleAppCloseCommand("close video"))

        val processor = AriaCommandProcessor(application, inMemoryDb.ariaDao())
        val bulkRes = processor.processCommand("Background apps band karo", "Boss") as AriaCommandResult.TextResponse
        assertEquals("CLOSE_APPS_BEST_EFFORT", bulkRes.category)
        assertTrue(
            bulkRes.response.contains("Android", ignoreCase = true) ||
                bulkRes.response.contains("Accessibility", ignoreCase = true)
        )

        val singleRes = processor.processCommand("Instagram close karo", "Boss") as AriaCommandResult.TextResponse
        assertEquals("CLOSE_APPS_BEST_EFFORT", singleRes.category)
        assertTrue(singleRes.response.contains("Android", ignoreCase = true))
    }

    // -------------------------------------------------------------------------
    // GLOBAL THEME TOGGLE (JARVIS DARK MODE <-> HIGH-CONTRAST LIGHT MODE)
    // -------------------------------------------------------------------------
    private fun wcagContrastRatio(foreground: Color, background: Color): Double {
        val fgLum = foreground.luminance().toDouble()
        val bgLum = background.luminance().toDouble()
        val brighter = maxOf(fgLum, bgLum)
        val darker = minOf(fgLum, bgLum)
        return (brighter + 0.05) / (darker + 0.05)
    }

    @Test
    fun `theme preferences default to Jarvis Dark persist High-Contrast Light and meet WCAG contrast`() {
        assertTrue(ThemePreferencesManager.getIsDarkTheme(application))

        val initialVm = AriaViewModel(application)
        assertTrue(initialVm.isDarkTheme.value)

        // Toggle to High-Contrast Light and verify persistence across restart
        assertFalse(initialVm.toggleTheme())
        assertFalse(initialVm.isDarkTheme.value)
        assertFalse(ThemePreferencesManager.getIsDarkTheme(application))

        val restartedVm = AriaViewModel(application)
        assertFalse(restartedVm.isDarkTheme.value)

        restartedVm.setDarkTheme(true)
        assertTrue(restartedVm.isDarkTheme.value)
        assertTrue(ThemePreferencesManager.getIsDarkTheme(application))

        // Verify Light Mode frosted glass & typography legibility (WCAG AA >= 4.5:1)
        val lightSurface = LightArcColors.surfaceDark.compositeOver(LightArcColors.deepSpace)
        assertTrue(wcagContrastRatio(LightArcColors.textPrimary, lightSurface) >= 7.0)
        assertTrue(wcagContrastRatio(LightArcColors.textSecondary, lightSurface) >= 4.5)
        assertTrue(wcagContrastRatio(LightArcColors.electricCyan, lightSurface) >= 4.5)
        assertTrue(wcagContrastRatio(LightArcColors.electricEmerald, lightSurface) >= 4.5)
        assertTrue(wcagContrastRatio(LightArcColors.reactorGold, lightSurface) >= 4.5)
        assertTrue(wcagContrastRatio(LightArcColors.onAccent, LightArcColors.electricCyan) >= 4.5)

        // Verify Dark Mode Jarvis HUD typography & button ink contrast
        val darkSurface = DarkArcColors.surfaceDark.compositeOver(DarkArcColors.deepSpace)
        assertTrue(wcagContrastRatio(DarkArcColors.textPrimary, darkSurface) >= 7.0)
        assertTrue(wcagContrastRatio(DarkArcColors.textSecondary, darkSurface) >= 4.5)
        assertTrue(wcagContrastRatio(DarkArcColors.onAccent, DarkArcColors.electricCyan) >= 7.0)
    }

    @Test
    fun `VoiceHudScreen and SettingsScreen toggle between Jarvis Dark and High-Contrast Light`() {
        val viewModel = AriaViewModel(application)
        assertTrue(viewModel.isDarkTheme.value)

        composeTestRule.setContent {
            val isDark by viewModel.isDarkTheme.collectAsState()
            AriaTheme(darkTheme = isDark) {
                VoiceHudScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("hud_theme_toggle_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("hud_theme_toggle_button").performClick()
        composeTestRule.waitForIdle()
        assertFalse(viewModel.isDarkTheme.value)

        composeTestRule.onNodeWithTag("hud_theme_toggle_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(viewModel.isDarkTheme.value)
    }

    @Test
    fun `SettingsScreen displays Appearance section and toggles theme switch`() {
        val viewModel = AriaViewModel(application)
        composeTestRule.setContent {
            val isDark by viewModel.isDarkTheme.collectAsState()
            AriaTheme(darkTheme = isDark) {
                SettingsScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("settings_section_theme").assertIsDisplayed()
        composeTestRule.onNodeWithText("Theme: Jarvis Dark").assertIsDisplayed()

        composeTestRule.onNodeWithTag("settings_theme_switch").performClick()
        composeTestRule.waitForIdle()

        assertFalse(viewModel.isDarkTheme.value)
        composeTestRule.onNodeWithText("Theme: High-Contrast Light").assertIsDisplayed()
    }
}
