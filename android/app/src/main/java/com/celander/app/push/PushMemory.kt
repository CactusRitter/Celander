package com.celander.app.push

import android.content.SharedPreferences
import org.json.JSONObject

/**
 * Calendars Google refuses to watch (holidays and the like: `pushNotSupportedForRequestedResource`), so that they are not
 * asked again on every start and every day. They are asked again after [RETRY_AFTER_MILLIS], or when the account signs in
 * again or is removed ([forget]). The polling syncs them as always.
 */
internal class PushUnsupported(private val prefs: SharedPreferences, private val now: () -> Long = System::currentTimeMillis) {
    fun skips(email: String, calendarId: String): Boolean {
        val since = load(email).optLong(calendarId, 0L)
        // A clock set back must not keep a calendar skipped for longer.
        return since != 0L && now() - since in 0 until RETRY_AFTER_MILLIS
    }

    fun remember(email: String, calendarId: String) {
        prefs.edit().putString(key(email), load(email).put(calendarId, now()).toString()).apply()
    }

    fun forget(email: String) = prefs.edit().remove(key(email)).apply()

    private fun load(email: String): JSONObject =
        runCatching { JSONObject(prefs.getString(key(email), null) ?: "{}") }.getOrDefault(JSONObject())

    private fun key(email: String) = "unsupported_" + email.lowercase()

    companion object {
        const val RETRY_AFTER_MILLIS = 30L * 24 * 60 * 60 * 1000

        /** Only Google's "this calendar cannot be watched at all"; any other refusal is tried again as usual. */
        fun isPermanent(code: Int, reason: String?): Boolean = code == 400 && reason?.contains("pushNotSupportedForRequestedResource") == true
    }
}

/**
 * Gathers the wake-ups of an account: a change made at the provider brings several within a few seconds. Each one is counted
 * ([note]) and followed by a [run]; a run syncs only when something was counted after the last good sync began, and not
 * sooner than [SPACING_MILLIS] after the previous one began. So the first wake-up syncs at once, those that follow share one
 * more sync, and none is left without a sync that started after it. Runs of one account must not overlap.
 */
internal class PushWakeUps(
    private val prefs: SharedPreferences,
    private val now: () -> Long = System::currentTimeMillis,
    private val pause: suspend (Long) -> Unit = { kotlinx.coroutines.delay(it) },
) {
    fun note(email: String) = synchronized(LOCK) {
        // Written at once: the work that follows survives the process, the count has to as well.
        prefs.edit().putLong(noted(email), prefs.getLong(noted(email), 0L) + 1).commit()
        Unit
    }

    /** False when the sync failed: the wake-ups stay pending. */
    suspend fun run(email: String, sync: suspend () -> Boolean): Boolean {
        if (!pending(email)) return true
        val wait = (prefs.getLong(started(email), 0L) + SPACING_MILLIS - now()).coerceIn(0L, SPACING_MILLIS)
        if (wait > 0) pause(wait)
        // Read after the pause: what arrived meanwhile is covered by this sync.
        val covered = prefs.getLong(noted(email), 0L)
        prefs.edit().putLong(started(email), now()).apply()
        if (!sync()) return false
        prefs.edit().putLong(done(email), covered).apply()
        return true
    }

    private fun pending(email: String) = prefs.getLong(noted(email), 0L) > prefs.getLong(done(email), 0L)

    private fun noted(email: String) = "noted_" + email.lowercase()

    private fun done(email: String) = "done_" + email.lowercase()

    private fun started(email: String) = "started_" + email.lowercase()

    companion object {
        const val SPACING_MILLIS = 10_000L
        private val LOCK = Any()
    }
}
