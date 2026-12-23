package io.github.serifdrms.heyclaude

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import io.github.serifdrms.heyclaude.service.ListenerService

/**
 * Invisible screen used by the tile and the reboot reminder. Android only allows a microphone
 * service to start while the app is visible, so this stays up just long enough to start it.
 * Not exported: other apps can't use it to turn the microphone on.
 */
class StartListeningActivity : Activity() {

    private var started = false

    override fun onResume() {
        super.onResume()
        if (started) return
        started = true
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            startActivity(Intent(this, MainActivity::class.java))
            finish()
            return
        }
        ListenerService.start(this)
        Toast.makeText(applicationContext, R.string.started_toast, Toast.LENGTH_SHORT).show()
        Handler(Looper.getMainLooper()).postDelayed(::finish, 700)
    }
}
