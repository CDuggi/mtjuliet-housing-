package io.github.serifdrms.heyclaude.locked

import android.app.KeyguardManager
import android.content.Context
import android.os.SystemClock
import android.util.Log
import io.github.serifdrms.heyclaude.service.Notifications
import io.github.serifdrms.heyclaude.settings.AppSettings
import io.github.serifdrms.heyclaude.shizuku.ShizukuBridge

/** Gets the phone unlocked, by typing the saved PIN or by asking for the fingerprint. */
class Unlocker(private val context: Context, private val settings: AppSettings) {

    private val keyguard = context.getSystemService(KeyguardManager::class.java)
    private val pins = PinStore(context)

    /**
     * Blocks until the phone is unlocked or the user doesn't respond; call off the main thread.
     * @param voiceMayUnlock whether the match was good enough to type the PIN
     */
    fun unlock(voiceMayUnlock: Boolean): Boolean {
        if (!ShizukuBridge.showUnlockPrompt()) return false
        if (waitUnlocked(PROMPT_MS)) return true
        if (voiceMayUnlock && settings.voiceUnlock) typePin()
        return waitUnlocked(USER_MS)
    }

    private fun typePin() {
        val pin = pins.load() ?: return
        // Checked right before typing, so the PIN can't end up in an app.
        if (!keyguard.isKeyguardLocked) return
        ShizukuBridge.typePin(pin)
        if (!waitUnlocked(AUTO_CONFIRM_MS) && keyguard.isKeyguardLocked) ShizukuBridge.pressEnter()
        if (waitUnlocked(CONFIRM_MS)) {
            settings.unlockFailures = 0
            return
        }
        Log.w("Unlocker", "PIN was not accepted")
        // Android locks the owner out after several wrong PINs, so give up early.
        if (++settings.unlockFailures >= MAX_FAILURES) {
            settings.voiceUnlock = false
            settings.unlockFailures = 0
            Notifications.voiceUnlockDisabled(context)
        }
    }

    private fun waitUnlocked(timeoutMs: Long): Boolean {
        val end = SystemClock.elapsedRealtime() + timeoutMs
        while (keyguard.isKeyguardLocked) {
            if (SystemClock.elapsedRealtime() >= end) return false
            Thread.sleep(100)
        }
        return true
    }

    private companion object {
        const val PROMPT_MS = 900L
        const val AUTO_CONFIRM_MS = 1_200L
        const val CONFIRM_MS = 2_500L
        const val USER_MS = 15_000L
        const val MAX_FAILURES = 2
    }
}
