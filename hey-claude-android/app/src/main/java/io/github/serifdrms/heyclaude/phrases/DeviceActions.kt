package io.github.serifdrms.heyclaude.phrases

import android.content.Context
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.text.format.DateFormat
import android.util.Log
import android.view.KeyEvent
import androidx.annotation.StringRes
import io.github.serifdrms.heyclaude.R
import java.util.Date

/** Things a phrase can do without opening an app. All of them are harmless on a locked phone. */
enum class DeviceAction(@param:StringRes val label: Int, @param:StringRes val suggestion: Int) {
    FLASHLIGHT(R.string.device_flashlight, R.string.device_flashlight_say),
    PLAY_PAUSE(R.string.device_play, R.string.device_play_say),
    NEXT_TRACK(R.string.device_next, R.string.device_next_say),
    SAY_TIME(R.string.device_time, R.string.device_time_say),
    SAY_BATTERY(R.string.device_battery, R.string.device_battery_say),
    FIND_PHONE(R.string.device_find, R.string.device_find_say),
}

/** Use from the main thread. */
class DeviceActions(private val context: Context) {

    private val main = Handler(Looper.getMainLooper())
    private val audio = context.getSystemService(AudioManager::class.java)
    private val cameras = context.getSystemService(CameraManager::class.java)
    private var torchOn = false
    private var speech: TextToSpeech? = null
    private var ringing: MediaPlayer? = null
    private var volumeBefore = 0
    private val stopRinging = Runnable { stopFinding() }

    private val torchWatch = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (cameraId == torchCamera) torchOn = enabled
        }
    }

    private val torchCamera: String? by lazy {
        runCatching {
            cameras.cameraIdList.firstOrNull {
                cameras.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        }.getOrNull()
    }

    init {
        cameras.registerTorchCallback(torchWatch, main)
    }

    fun run(action: DeviceAction): Boolean {
        when (action) {
            DeviceAction.FLASHLIGHT -> return toggleTorch()
            DeviceAction.PLAY_PAUSE -> mediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            DeviceAction.NEXT_TRACK -> mediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
            DeviceAction.SAY_TIME ->
                say(context.getString(R.string.speak_time, DateFormat.getTimeFormat(context).format(Date())))
            DeviceAction.SAY_BATTERY -> {
                val level = context.getSystemService(BatteryManager::class.java)
                    .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                say(context.getString(R.string.speak_battery, level))
            }
            DeviceAction.FIND_PHONE -> return ring()
        }
        return true
    }

    private fun toggleTorch(): Boolean = try {
        cameras.setTorchMode(torchCamera ?: return false, !torchOn)
        true
    } catch (e: CameraAccessException) {
        Log.w(TAG, "Flashlight is not available", e)
        false
    }

    private fun mediaKey(code: Int) {
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }

    private fun say(text: String) {
        val ready = speech
        if (ready != null) {
            ready.speak(text, TextToSpeech.QUEUE_FLUSH, null, "say")
            return
        }
        var engine: TextToSpeech? = null
        engine = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                main.post {
                    speech = engine
                    engine?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "say")
                }
            }
        }
    }

    /** Rings at full alarm volume until the phone is unlocked, but not longer than [RING_MS]. */
    private fun ring(): Boolean {
        stopFinding()
        val sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE) ?: return false
        volumeBefore = audio.getStreamVolume(AudioManager.STREAM_ALARM)
        val player = MediaPlayer()
        return try {
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            player.setDataSource(context, sound)
            player.isLooping = true
            player.prepare()
            audio.setStreamVolume(AudioManager.STREAM_ALARM, audio.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0)
            player.start()
            ringing = player
            main.postDelayed(stopRinging, RING_MS)
            true
        } catch (e: Exception) {
            Log.w(TAG, "Could not ring", e)
            player.release()
            false
        }
    }

    fun stopFinding() {
        main.removeCallbacks(stopRinging)
        val player = ringing ?: return
        ringing = null
        player.stop()
        player.release()
        audio.setStreamVolume(AudioManager.STREAM_ALARM, volumeBefore, 0)
    }

    fun close() {
        stopFinding()
        cameras.unregisterTorchCallback(torchWatch)
        speech?.shutdown()
    }

    companion object {
        private const val TAG = "DeviceActions"
        const val RING_MS = 20_000L
    }
}
