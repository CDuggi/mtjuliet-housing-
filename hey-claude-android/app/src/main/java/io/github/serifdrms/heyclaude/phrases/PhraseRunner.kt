package io.github.serifdrms.heyclaude.phrases

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import io.github.serifdrms.heyclaude.launch.ClaudeLauncher
import io.github.serifdrms.heyclaude.shizuku.ShizukuBridge

enum class PhraseResult {
    /** Android confirmed that the app was opened. */
    OPENED,

    /** We asked Android, but it may drop background launches without telling us. */
    UNCONFIRMED,
    FAILED,
}

object PhraseRunner {

    private const val MAPS = "com.google.android.apps.maps"

    /** Null if the phrase opens nothing, or its app has been uninstalled. */
    fun intent(context: Context, phrase: Phrase): Intent? = when (phrase.action) {
        PhraseAction.NAVIGATE ->
            Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=" + Uri.encode(phrase.target))).setPackage(MAPS)
        PhraseAction.OPEN_APP -> context.packageManager.getLaunchIntentForPackage(phrase.target)
        PhraseAction.DEVICE -> null
    }?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Prefers Shizuku, which may open apps from the background. Blocks; call off the main thread. */
    fun run(context: Context, phrase: Phrase): PhraseResult {
        val intent = intent(context, phrase) ?: return PhraseResult.FAILED
        val component = intent.component
        val opened = when {
            phrase.action == PhraseAction.NAVIGATE -> ShizukuBridge.navigate(phrase.target)
            component != null -> ShizukuBridge.openApp(component)
            else -> false
        }
        if (opened) return PhraseResult.OPENED

        val visible = ClaudeLauncher.isAppVisible()
        if (!Settings.canDrawOverlays(context) && !visible) return PhraseResult.FAILED
        return try {
            context.startActivity(intent)
            if (visible) PhraseResult.OPENED else PhraseResult.UNCONFIRMED
        } catch (e: ActivityNotFoundException) {
            PhraseResult.FAILED
        }
    }
}
