package com.example.assistant

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.util.Log
import com.example.assistant.accessibility.AriaAccessibilityGestureService
import com.example.assistant.accessibility.GestureResult

sealed class AppCloseBestEffortResult {
    data class RecentsActionAttempted(val message: String, val clearedAutomatically: Boolean) : AppCloseBestEffortResult()
    data class AppInfoOpened(val appName: String, val packageName: String, val message: String) : AppCloseBestEffortResult()
    data class LimitationNotice(val message: String) : AppCloseBestEffortResult()
}

/**
 * AppCloseBestEffortHandler:
 *
 * IMPORTANT ANDROID OS SECURITY RESTRICTION:
 * - Android strictly blocks all third-party apps from force-closing (`forceStopPackage`) or killing
 *   other user/foreground apps directly (`android.permission.FORCE_STOP_PACKAGES` is a signature-only
 *   system permission unavailable to Play Store / standard apps, and `ActivityManager.killBackgroundProcesses`
 *   only reclaims idle cached background processes without closing active apps).
 *
 * Best-Effort Mobile Adaptation (APEX desktop app-close parity):
 * 1. For `"Background apps band karo"` / `"Recent apps clear karo"`: triggers `GLOBAL_ACTION_RECENTS` via
 *    Accessibility Service and clicks Android's "Clear all" / "Close all" button if exposed in the launcher UI.
 * 2. For `"[App naam] close karo"` (e.g., "Instagram close karo"): resolves the app package and opens
 *    Android's **App Info** screen (`Settings.ACTION_APPLICATION_DETAILS_SETTINGS`) so the user can tap
 *    **Force Stop**, while honestly informing the user about Android's OS security restriction.
 */
object AppCloseBestEffortHandler {

    private const val TAG = "ARC_APP_CLOSE"

    fun isBulkCloseAppsCommand(queryLower: String): Boolean {
        return queryLower.contains("background apps band") ||
            queryLower.contains("background app band") ||
            queryLower.contains("close background apps") ||
            queryLower.contains("close all apps") ||
            queryLower.contains("saare apps band") ||
            queryLower.contains("sabhi apps band") ||
            queryLower.contains("recent apps clear") ||
            queryLower.contains("clear recent apps") ||
            queryLower.contains("clear background apps") ||
            queryLower.contains("background tasks clear")
    }

    /**
     * Detects "[App naam] close karo" / "[App naam] band karo" while intentionally yielding
     * to existing in-app browser/hardware commands ("close youtube", "close browser", "torch band", etc.).
     */
    fun isSingleAppCloseCommand(queryLower: String): Boolean {
        val isHardwareWord = queryLower.contains("torch") ||
            queryLower.contains("flashlight") ||
            queryLower.contains("wifi") ||
            queryLower.contains("wi-fi") ||
            queryLower.contains("bluetooth") ||
            queryLower.contains("awaaz") ||
            queryLower.contains("siren") ||
            queryLower.contains("security") ||
            queryLower.contains("browser") ||
            queryLower.contains("video")
        if (isHardwareWord) return false

        return extractTargetAppNameToClose(queryLower) != null
    }

    fun extractTargetAppNameToClose(rawQuery: String): String? {
        val lower = rawQuery.lowercase().trim()
        val hasCloseVerb = lower.contains("close ") ||
            lower.contains(" close") ||
            lower.contains("band karo") ||
            lower.contains("band kr") ||
            lower.contains("force stop") ||
            lower.contains("kill ")
        if (!hasCloseVerb) return null

        val cleaned = lower
            .replace(Regex("\\b(app|application|ko|please|abhi|turant|close|band karo|band kar do|band kr|karo|kar do|force stop|kill)\\b"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return cleaned.takeIf { it.length >= 2 }
    }

    suspend fun handleCloseAppsCommand(context: Context, rawQuery: String): AppCloseBestEffortResult {
        val lower = rawQuery.lowercase().trim()

        if (isBulkCloseAppsCommand(lower)) {
            val isAccEnabled = AriaAccessibilityGestureService.checkAccessibilityEnabled(context) ||
                AriaAccessibilityGestureService.isServiceRunning()
            if (!isAccEnabled) {
                return AppCloseBestEffortResult.LimitationNotice(
                    "Android security third-party apps ko background apps silently kill karne ki permission nahi deta. Best-effort 'Clear All' ke liye Settings > Accessibility me 'ARC Voice Gestures' ON karein, ya Android Recents swipe up se clear karein."
                )
            }

            val gestureRes = AriaAccessibilityGestureService.openRecentsAndClearAllBestEffortSuspend()
            return when (gestureRes) {
                is GestureResult.Success -> AppCloseBestEffortResult.RecentsActionAttempted(
                    message = gestureRes.message,
                    clearedAutomatically = true
                )
                is GestureResult.Failure -> AppCloseBestEffortResult.RecentsActionAttempted(
                    message = gestureRes.message,
                    clearedAutomatically = false
                )
            }
        }

        val targetName = extractTargetAppNameToClose(rawQuery)
        if (targetName != null) {
            return openAppInfoSettingsForForceStop(context, targetName)
        }

        return AppCloseBestEffortResult.LimitationNotice(
            "Android OS security ki wajah se ARC doosre apps ko directly force-close nahi kar sakta. App ka naam batayein to main uska App Info page khol dunga."
        )
    }

    fun openAppInfoSettingsForForceStop(context: Context, appQuery: String): AppCloseBestEffortResult {
        val clean = appQuery.lowercase().trim()
        val targetInfo = SmartAppOpener.appDictionary.entries.firstOrNull { (key, _) ->
            clean == key || clean.contains(key) || key.contains(clean)
        }?.value ?: SmartAppOpener.findInstalledAppByLabel(context, clean)

        if (targetInfo == null) {
            return AppCloseBestEffortResult.LimitationNotice(
                "Android third-party apps ko directly close karne ki anumati nahi deta, aur '$appQuery' device me mila nahi. Aap Recents screen se ise swipe-close kar sakte hain."
            )
        }

        return try {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", targetInfo.packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            Log.d(TAG, "Opened App Info for Force Stop: ${targetInfo.appName} (${targetInfo.packageName})")
            AppCloseBestEffortResult.AppInfoOpened(
                appName = targetInfo.appName,
                packageName = targetInfo.packageName,
                message = "Android security ke kaaran third-party app doosre app ko directly force-close nahi kar sakta. Maine ${targetInfo.appName} ka App Info page khol diya hai — aap 'Force Stop' tap karke ise turant band kar sakte hain."
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to open App Info for ${targetInfo.packageName}: ${e.message}")
            AppCloseBestEffortResult.LimitationNotice(
                "Android OS security ki wajah se ${targetInfo.appName} ko directly band nahi kiya ja sakta, aur App Info settings open nahi ho saki."
            )
        }
    }
}
