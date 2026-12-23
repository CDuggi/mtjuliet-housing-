package io.github.serifdrms.heyclaude.phrases

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import io.github.serifdrms.heyclaude.launch.ClaudeLauncher

object PhraseRunner {

    private const val MAPS = "com.google.android.apps.maps"

    /** Null if the app the phrase opens has been uninstalled. */
    fun intent(context: Context, phrase: Phrase): Intent? = when (phrase.action) {
        PhraseAction.NAVIGATE ->
            Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=" + Uri.encode(phrase.target))).setPackage(MAPS)
        PhraseAction.OPEN_APP -> context.packageManager.getLaunchIntentForPackage(phrase.target)
    }?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** False if the target is missing or Android wouldn't let us open it from the background. */
    fun run(context: Context, phrase: Phrase): Boolean {
        val intent = intent(context, phrase) ?: return false
        if (!Settings.canDrawOverlays(context) && !ClaudeLauncher.isAppVisible()) return false
        return try {
            context.startActivity(intent)
            true
        } catch (e: ActivityNotFoundException) {
            false
        }
    }
}
