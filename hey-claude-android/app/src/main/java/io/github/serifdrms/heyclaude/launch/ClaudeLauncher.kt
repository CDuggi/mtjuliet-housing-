package io.github.serifdrms.heyclaude.launch

import android.app.ActivityManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.util.Log
import io.github.serifdrms.heyclaude.shizuku.ShizukuBridge

enum class LaunchMethod {
    /**
     * Presses the assistant key through Shizuku. Android then starts the default assistant the
     * same way the side key does, which for Claude opens straight into listening.
     */
    ASSIST_KEY,

    /**
     * Sends ACTION_ASSIST to Claude. Works without Shizuku, but Claude opens its text chat.
     */
    ASSIST_INTENT,
}

enum class LaunchResult {
    OPENED_VOICE,
    OPENED_TEXT,

    /** Android doesn't let us open another app from the background without the overlay permission. */
    BLOCKED,
    FAILED,
}

object ClaudeLauncher {

    const val PACKAGE = "com.anthropic.claude"
    private const val TAG = "ClaudeLauncher"

    fun isInstalled(context: Context): Boolean = try {
        context.packageManager.getPackageInfo(PACKAGE, 0)
        true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    /**
     * Opens Claude with [method], falling back to the text chat if Shizuku isn't available.
     * May block for a moment on the Shizuku path, so call it off the main thread.
     */
    fun launch(context: Context, method: LaunchMethod): LaunchResult {
        if (method == LaunchMethod.ASSIST_KEY && ShizukuBridge.pressAssistKey()) {
            return LaunchResult.OPENED_VOICE
        }
        // Android drops a blocked background launch silently, so check before trying.
        if (!Settings.canDrawOverlays(context) && !isAppVisible()) return LaunchResult.BLOCKED
        return if (openTextChat(context)) LaunchResult.OPENED_TEXT else LaunchResult.FAILED
    }

    internal fun isAppVisible(): Boolean {
        val info = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(info)
        return info.importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
    }

    fun textChatIntent(context: Context): Intent? {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_ASSIST).setPackage(PACKAGE)
            .takeIf { pm.resolveActivity(it, PackageManager.MATCH_DEFAULT_ONLY) != null }
            ?: pm.getLaunchIntentForPackage(PACKAGE)
        return intent?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    private fun openTextChat(context: Context): Boolean {
        val intent = textChatIntent(context) ?: return false
        return try {
            context.startActivity(intent)
            true
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "Claude could not be opened", e)
            false
        } catch (e: SecurityException) {
            Log.w(TAG, "Launch refused", e)
            false
        }
    }
}
