package io.github.serifdrms.heyclaude.shizuku

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.annotation.Keep
import io.github.serifdrms.heyclaude.locked.PinStore
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

/**
 * Runs in a separate process that Shizuku starts with shell (adb) privileges.
 *
 * It deliberately exposes a few narrow operations: press the assistant key, navigate with
 * Google Maps, open an app's launcher screen, and show and fill in the unlock screen. The
 * commands are fixed and never pass through a shell, so the caller can't run anything else.
 */
class AssistKeyService() : IAssistKeyService.Stub() {

    @Keep
    @Suppress("UNUSED_PARAMETER")
    constructor(context: Context) : this()

    override fun destroy() {
        exitProcess(0)
    }

    override fun pressAssistKey(): Boolean = run("/system/bin/input", "keyevent", "KEYCODE_ASSIST")

    override fun navigate(place: String): Boolean = startActivity(
        "-a", "android.intent.action.VIEW",
        "-d", "google.navigation:q=" + Uri.encode(place),
        "-p", "com.google.android.apps.maps",
    )

    override fun openApp(component: String): Boolean {
        val name = ComponentName.unflattenFromString(component) ?: return false
        return startActivity(
            "-a", "android.intent.action.MAIN",
            "-c", "android.intent.category.LAUNCHER",
            "-n", name.flattenToString(),
        )
    }

    override fun showUnlockPrompt(): Boolean =
        run("/system/bin/input", "keyevent", "KEYCODE_WAKEUP") && run("/system/bin/wm", "dismiss-keyguard")

    override fun typePin(pin: String): Boolean =
        PinStore.isValid(pin) && run("/system/bin/input", "text", pin)

    override fun pressEnter(): Boolean = run("/system/bin/input", "keyevent", "KEYCODE_ENTER")

    private fun startActivity(vararg args: String): Boolean =
        run("/system/bin/cmd", "activity", "start", "--user", "current", "-f", "0x10000000", *args)

    private fun run(vararg command: String): Boolean = try {
        val process = ProcessBuilder(*command).redirectErrorStream(true).start()
        val finished = process.waitFor(5, TimeUnit.SECONDS)
        if (!finished) process.destroy()
        // "activity start" can report an error in its output and still exit with 0.
        val output = if (finished) process.inputStream.bufferedReader().readText() else "timed out"
        val ok = finished && process.exitValue() == 0 && !output.contains("Error")
        // Never log the command itself: it can contain the PIN.
        if (!ok) Log.w(TAG, "${command.first()} failed")
        ok
    } catch (e: Exception) {
        Log.e(TAG, "${command.first()} failed: ${e.javaClass.simpleName}")
        false
    }

    private companion object {
        const val TAG = "AssistKeyService"
    }
}
