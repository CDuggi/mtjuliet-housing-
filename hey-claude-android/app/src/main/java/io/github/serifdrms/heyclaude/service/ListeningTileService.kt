package io.github.serifdrms.heyclaude.service

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import io.github.serifdrms.heyclaude.StartListeningActivity

/** Quick Settings tile that turns listening on and off. */
class ListeningTileService : TileService() {

    override fun onStartListening() = show(ListenerState.status.value.isRunning)

    override fun onClick() {
        if (ListenerState.status.value.isRunning) {
            ListenerService.stop(this)
            show(false)
            return
        }
        // The microphone can only be started while one of our screens is visible.
        val intent = Intent(this, StartListeningActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (isLocked) unlockAndRun { open(intent) } else open(intent)
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun open(intent: Intent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 20, intent, PendingIntent.FLAG_IMMUTABLE))
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    private fun show(on: Boolean) {
        val tile = qsTile ?: return
        tile.state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.updateTile()
    }
}
