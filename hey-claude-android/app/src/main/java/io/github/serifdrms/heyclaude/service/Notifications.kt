package io.github.serifdrms.heyclaude.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import io.github.serifdrms.heyclaude.MainActivity
import io.github.serifdrms.heyclaude.R
import io.github.serifdrms.heyclaude.StartListeningActivity
import io.github.serifdrms.heyclaude.launch.ClaudeLauncher
import io.github.serifdrms.heyclaude.phrases.Phrase
import io.github.serifdrms.heyclaude.phrases.PhraseRunner
import io.github.serifdrms.heyclaude.shizuku.ShizukuBridge
import io.github.serifdrms.heyclaude.shizuku.ShizukuStatus

/** One-off notifications that need a tap. The ongoing one lives in [ListenerService]. */
object Notifications {
    private const val CHANNEL_ALERTS = "alerts"
    private const val ID_RESTART = 2
    private const val ID_OPEN_CLAUDE = 3
    private const val ID_SHIZUKU = 4
    private const val ID_PHRASE = 5
    private const val ID_UNLOCK = 6
    private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

    /** Android doesn't let a microphone service start by itself after a reboot, so ask for one tap. */
    fun askToRestart(context: Context) = post(
        context, ID_RESTART, R.string.restart_title, R.string.restart_text,
        PendingIntent.getActivity(context, 10, Intent(context, StartListeningActivity::class.java), FLAGS),
    )

    fun cancelRestart(context: Context) = manager(context).cancel(ID_RESTART)

    /** The wake word was heard, but Android wouldn't let us open Claude over the current app. */
    fun offerClaude(context: Context) {
        val intent = ClaudeLauncher.textChatIntent(context) ?: return
        post(
            context, ID_OPEN_CLAUDE, R.string.blocked_title,
            if (ShizukuBridge.status.value == ShizukuStatus.READY) R.string.blocked_text_ready else R.string.blocked_text,
            PendingIntent.getActivity(context, 11, intent, FLAGS),
        )
    }

    /** A phrase was heard, but Android wouldn't let us open its app. */
    fun offerPhrase(context: Context, phrase: Phrase) {
        val intent = PhraseRunner.intent(context, phrase) ?: Intent(context, MainActivity::class.java)
        post(
            context, ID_PHRASE, R.string.phrase_blocked_title, R.string.phrase_blocked_text,
            PendingIntent.getActivity(context, 13, intent, FLAGS),
        )
    }

    fun voiceUnlockDisabled(context: Context) = post(
        context, ID_UNLOCK, R.string.unlock_disabled_title, R.string.unlock_disabled_text,
        PendingIntent.getActivity(context, 14, Intent(context, MainActivity::class.java), FLAGS),
    )

    fun shizukuStopped(context: Context) {
        val intent = context.packageManager.getLaunchIntentForPackage(ShizukuBridge.MANAGER_PACKAGE) ?: return
        post(
            context, ID_SHIZUKU, R.string.shizuku_stopped_title, R.string.shizuku_stopped_text,
            PendingIntent.getActivity(context, 12, intent, FLAGS),
        )
    }

    private fun manager(context: Context) = context.getSystemService(NotificationManager::class.java)

    private fun post(context: Context, id: Int, title: Int, text: Int, tap: PendingIntent) {
        val manager = manager(context)
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ALERTS, context.getString(R.string.channel_alerts), NotificationManager.IMPORTANCE_HIGH,
            ),
        )
        val body = context.getString(text)
        manager.notify(
            id,
            NotificationCompat.Builder(context, CHANNEL_ALERTS)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(context.getString(title))
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setContentIntent(tap)
                .setAutoCancel(true)
                .build(),
        )
    }
}
