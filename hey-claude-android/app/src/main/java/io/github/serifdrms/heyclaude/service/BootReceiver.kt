package io.github.serifdrms.heyclaude.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.serifdrms.heyclaude.settings.AppSettings

/** After a reboot or an app update, offers to turn listening back on if it was on before. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        if (AppSettings(context).wantsListening) Notifications.askToRestart(context)
    }
}
