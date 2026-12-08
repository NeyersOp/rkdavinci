package com.example.data.preferences

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

/**
 * Pure-Kotlin Guest session identity and client-side rate-limit / quota guard.
 *
 * Note: Firebase Anonymous Authentication is not provisioned on this backend, so
 * guest sessions are persisted locally via DataStore + Room using a stable unique
 * `guest_<id>` identifier, while cloud Gemini AI calls are attested by Firebase App Check.
 */
object GuestSessionPolicy {
    const val GUEST_ID_PREFIX = "guest_"
    const val LEGACY_OFFLINE_ID = "offline_local"
    const val GUEST_DAILY_CLOUD_AI_LIMIT = 5
    const val GUEST_MIN_AI_COOLDOWN_MS = 4_000L

    fun generateGuestId(): String {
        val compact = UUID.randomUUID().toString().replace("-", "").take(16)
        return "$GUEST_ID_PREFIX$compact"
    }

    fun isGuestUserId(userId: String): Boolean {
        return userId.startsWith(GUEST_ID_PREFIX) || userId == LEGACY_OFFLINE_ID || userId.isBlank()
    }

    fun shortDisplayCode(guestId: String): String {
        val suffix = guestId.removePrefix(GUEST_ID_PREFIX).take(6).uppercase(Locale.US)
        return if (suffix.isNotBlank()) "GUEST-$suffix" else "GUEST"
    }

    fun utcDayStamp(nowMs: Long = System.currentTimeMillis()): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return formatter.format(Date(nowMs))
    }

    data class GuestAiQuotaDecision(
        val allowed: Boolean,
        val remainingToday: Int,
        val nextDailyCount: Int,
        val quotaDay: String,
        val blockReason: String? = null
    )

    fun evaluateCloudAiQuota(
        currentCount: Int,
        savedDay: String,
        todayDay: String,
        lastCallMs: Long,
        nowMs: Long,
        maxDaily: Int = GUEST_DAILY_CLOUD_AI_LIMIT,
        cooldownMs: Long = GUEST_MIN_AI_COOLDOWN_MS
    ): GuestAiQuotaDecision {
        val effectiveCount = if (savedDay == todayDay) currentCount.coerceAtLeast(0) else 0
        if (effectiveCount >= maxDaily) {
            return GuestAiQuotaDecision(
                allowed = false,
                remainingToday = 0,
                nextDailyCount = effectiveCount,
                quotaDay = todayDay,
                blockReason = "Guest daily Cloud AI limit ($maxDaily/$maxDaily) reached. Sign in with Google for uninterrupted access, or use unlimited on-device tools (Scene Cuts, Beat Sync, Voice EQ, Denoise, TTS WAV)."
            )
        }
        if (lastCallMs > 0L && nowMs >= lastCallMs && (nowMs - lastCallMs) < cooldownMs) {
            val waitSec = ((cooldownMs - (nowMs - lastCallMs)) / 1000L).coerceAtLeast(1L)
            return GuestAiQuotaDecision(
                allowed = false,
                remainingToday = (maxDaily - effectiveCount).coerceAtLeast(0),
                nextDailyCount = effectiveCount,
                quotaDay = todayDay,
                blockReason = "Please wait ${waitSec}s between Guest Cloud AI requests (abuse-protection cooldown)."
            )
        }
        val nextCount = effectiveCount + 1
        return GuestAiQuotaDecision(
            allowed = true,
            remainingToday = (maxDaily - nextCount).coerceAtLeast(0),
            nextDailyCount = nextCount,
            quotaDay = todayDay
        )
    }

    fun remainingDailyQuota(
        currentCount: Int,
        savedDay: String,
        todayDay: String = utcDayStamp(),
        maxDaily: Int = GUEST_DAILY_CLOUD_AI_LIMIT
    ): Int {
        val used = if (savedDay == todayDay) currentCount.coerceAtLeast(0) else 0
        return (maxDaily - used).coerceAtLeast(0)
    }
}
