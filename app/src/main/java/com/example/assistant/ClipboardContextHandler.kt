package com.example.assistant

import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.assistant.security.PermissionCategory
import com.example.assistant.security.PermissionUsageLogManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class ClipboardContentType {
    EMPTY,
    URL,
    ADDRESS,
    PHONE,
    EMAIL,
    SENSITIVE_OTP_OR_KEY,
    TEXT
}

data class ClipboardAnalysisResult(
    val contentType: ClipboardContentType,
    val rawText: String,
    val spokenResponse: String,
    val suggestedUrl: String? = null
)

/**
 * ClipboardContextHandler (Privacy-First On-Demand Reader):
 *
 * STRICT PRIVACY GUARANTEE:
 * - Reads Android ClipboardManager ONLY when the user explicitly triggers a command
 *   ("Clipboard check karo", "Ye kya hai", "Read clipboard").
 * - ZERO background listeners, ZERO polling, ZERO silent clipboard monitoring.
 */
object ClipboardContextHandler {

    private const val TAG = "ARC_CLIPBOARD"

    fun isClipboardCommand(queryLower: String): Boolean {
        return queryLower.contains("clipboard") ||
            queryLower.contains("copied text") ||
            queryLower.contains("what did i copy") ||
            queryLower.contains("maine kya copy") ||
            queryLower == "ye kya hai" ||
            queryLower == "yeh kya hai" ||
            queryLower.contains("clipboard me kya")
    }

    /**
     * Reads the current primary clip on the Main thread ONLY upon explicit user command
     * and returns structured context analysis.
     */
    suspend fun readAndAnalyzeClipboard(context: Context): ClipboardAnalysisResult {
        val clipText = withContext(Dispatchers.Main) {
            try {
                val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                val clip = manager?.primaryClip
                if (clip != null && clip.itemCount > 0) {
                    clip.getItemAt(0).coerceToText(context)?.toString()?.trim().orEmpty()
                } else {
                    ""
                }
            } catch (e: Exception) {
                Log.w(TAG, "Clipboard read failed: ${e.message}")
                ""
            }
        }

        PermissionUsageLogManager.logUsage(
            context = context,
            category = PermissionCategory.SYSTEM,
            action = "Clipboard Check (User Command)",
            reason = "Read clipboard only after explicit voice/text request"
        )

        return analyzeClipboardText(clipText)
    }

    /**
     * Pure classifier analyzing clipboard text into URL, Physical Address, Phone, Email,
     * Sensitive OTP/API-key warning, or plain text summary.
     */
    fun analyzeClipboardText(rawText: String): ClipboardAnalysisResult {
        val trimmed = rawText.trim()
        if (trimmed.isBlank()) {
            return ClipboardAnalysisResult(
                contentType = ClipboardContentType.EMPTY,
                rawText = "",
                spokenResponse = "Boss, aapka clipboard abhi khaali hai."
            )
        }

        val lower = trimmed.lowercase()

        // 1. Sensitive OTP / Password / Private Token Check (never leak secrets aloud)
        val hasSecretKeyword = listOf("otp", "verification code", "one time password", "cvv", "atm pin", "password", "passcode", "secret")
            .any { lower.contains(it) }
        val looksLikeApiKey = Regex("\\b(sk-[A-Za-z0-9]{12,}|AIza[A-Za-z0-9_-]{20,}|ghp_[A-Za-z0-9]{20,})\\b")
            .containsMatchIn(trimmed)
        if (hasSecretKeyword || looksLikeApiKey) {
            return ClipboardAnalysisResult(
                contentType = ClipboardContentType.SENSITIVE_OTP_OR_KEY,
                rawText = "",
                spokenResponse = "Clipboard me ek verification code, OTP ya sensitive key lag rahi hai — security ke liye main ise zor se nahi padh raha, Boss."
            )
        }

        // 2. URL / Web Link Detection
        val urlRegex = Regex("(?i)\\b((?:https?://|www\\.)[^\\s]+|[a-z0-9-]+\\.(?:com|in|org|net|io|ai|co\\.in|edu)(?:/[^\\s]*)?)\\b")
        val urlMatch = urlRegex.find(trimmed)
        if (urlMatch != null && !trimmed.contains("@")) {
            val foundUrl = urlMatch.value
            val normalizedUrl = if (foundUrl.startsWith("http://", true) || foundUrl.startsWith("https://", true)) {
                foundUrl
            } else {
                "https://$foundUrl"
            }
            val host = try {
                Uri.parse(normalizedUrl).host?.removePrefix("www.") ?: foundUrl
            } catch (_: Exception) {
                foundUrl
            }
            return ClipboardAnalysisResult(
                contentType = ClipboardContentType.URL,
                rawText = trimmed,
                spokenResponse = "Clipboard me $host ka web link copied hai. Kya main ise browser me kholu, Boss?",
                suggestedUrl = normalizedUrl
            )
        }

        // 3. Email Address Detection
        val emailRegex = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")
        val emailMatch = emailRegex.find(trimmed)
        if (emailMatch != null) {
            val email = emailMatch.value
            return ClipboardAnalysisResult(
                contentType = ClipboardContentType.EMAIL,
                rawText = trimmed,
                spokenResponse = "Clipboard me ek email ID hai: $email. Kya aapko is par Gmail bhejna hai?"
            )
        }

        // 4. Phone Number Detection (digits only >= 10, no address words)
        val digitsOnly = trimmed.filter { it.isDigit() }
        val looksPurePhone = digitsOnly.length in 10..13 &&
            trimmed.length <= 20 &&
            trimmed.all { it.isDigit() || it in setOf('+', '-', ' ', '(', ')') }
        if (looksPurePhone) {
            return ClipboardAnalysisResult(
                contentType = ClipboardContentType.PHONE,
                rawText = trimmed,
                spokenResponse = "Clipboard me ek phone number hai: $trimmed. Kya main is par call lagau ya WhatsApp kholu?"
            )
        }

        // 5. Physical Address / Location Detection -> Offer Google Maps Route
        val addressIndicators = listOf(
            "road", "rd", "street", "st.", "st ", "sector", "block", "plot", "flat", "floor",
            "nagar", "vihar", "colony", "marg", "chowk", "bazaar", "phase", "enclave", "extension",
            "apartment", "apt", "tower", "complex", "lane", "gali", "mohalla", "pin", "pincode",
            "near ", "opp ", "opposite ", "behind ", "landmark",
            "delhi", "mumbai", "bangalore", "bengaluru", "noida", "gurgaon", "gurugram",
            "hyderabad", "pune", "jaipur", "lucknow", "chennai", "kolkata", "mathura"
        )
        val hasIndianPincode = Regex("\\b[1-9][0-9]{5}\\b").containsMatchIn(trimmed)
        val addressScore = addressIndicators.count { lower.contains(it) } + if (hasIndianPincode) 2 else 0
        val hasCommaStructure = trimmed.count { it == ',' } >= 1 && Regex("\\b\\d{1,5}\\b").containsMatchIn(trimmed)
        if (addressScore >= 1 || hasCommaStructure) {
            val preview = if (trimmed.length > 90) trimmed.take(90) + "..." else trimmed
            val mapsUrl = "https://www.google.com/maps/dir/?api=1&destination=" + Uri.encode(trimmed)
            return ClipboardAnalysisResult(
                contentType = ClipboardContentType.ADDRESS,
                rawText = trimmed,
                spokenResponse = "Clipboard me address lag raha hai: \"$preview\". Kya mai Google Maps me route dikhau?",
                suggestedUrl = mapsUrl
            )
        }

        // 6. General Text Summary
        val wordCount = trimmed.split(Regex("\\s+")).count { it.isNotBlank() }
        val preview = if (trimmed.length > 140) trimmed.take(140) + "..." else trimmed
        return ClipboardAnalysisResult(
            contentType = ClipboardContentType.TEXT,
            rawText = trimmed,
            spokenResponse = "Clipboard me $wordCount words ka text hai: \"$preview\""
        )
    }
}
