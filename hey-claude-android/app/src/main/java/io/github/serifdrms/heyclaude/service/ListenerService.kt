package io.github.serifdrms.heyclaude.service

import android.Manifest
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.media.AudioRecordingConfiguration
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import io.github.serifdrms.heyclaude.MainActivity
import io.github.serifdrms.heyclaude.R
import io.github.serifdrms.heyclaude.audio.MicCapture
import io.github.serifdrms.heyclaude.launch.ClaudeLauncher
import io.github.serifdrms.heyclaude.launch.LaunchMethod
import io.github.serifdrms.heyclaude.launch.LaunchResult
import io.github.serifdrms.heyclaude.locked.Unlocker
import io.github.serifdrms.heyclaude.phrases.DeviceAction
import io.github.serifdrms.heyclaude.phrases.DeviceActions
import io.github.serifdrms.heyclaude.phrases.PhraseResult
import io.github.serifdrms.heyclaude.phrases.PhraseRunner
import io.github.serifdrms.heyclaude.phrases.PhraseStore
import io.github.serifdrms.heyclaude.settings.AppSettings
import io.github.serifdrms.heyclaude.settings.LockedListening
import io.github.serifdrms.heyclaude.shizuku.ShizukuBridge
import io.github.serifdrms.heyclaude.wakeword.Detection
import io.github.serifdrms.heyclaude.wakeword.ModelIntegrityException
import io.github.serifdrms.heyclaude.wakeword.SilenceGate
import io.github.serifdrms.heyclaude.wakeword.VoiceCommand
import io.github.serifdrms.heyclaude.wakeword.WakeWordDetector
import io.github.serifdrms.heyclaude.wakeword.WakeWordEngine
import java.util.concurrent.Executors

/**
 * Foreground service that listens for the wake word, by default only while the phone is unlocked.
 *
 * Android only lets a microphone foreground service start while the app is on screen, so it
 * is started from the Start button and then keeps running. The microphone itself is opened
 * and closed as the screen is unlocked and locked.
 */
class ListenerService : Service() {

    private val main = Handler(Looper.getMainLooper())
    private lateinit var settings: AppSettings
    private lateinit var phrases: PhraseStore
    private var engine: WakeWordEngine? = null
    private var mic: MicCapture? = null
    private var receiverRegistered = false
    private var inCooldown = false
    private lateinit var device: DeviceActions
    private lateinit var wakeLock: PowerManager.WakeLock
    private var gate: SilenceGate? = null
    private var shizukuReminderShown = false

    /** Failed attempts since audio last arrived. */
    @Volatile private var micFailures = 0
    private val retryMic = Runnable { resumeIfAllowed() }

    // Shizuku calls block briefly, so they run here instead of on the main thread.
    private val background = Executors.newSingleThreadExecutor()

    private lateinit var audio: AudioManager

    // Claude keeps the microphone open while its voice mode is up. Listening at the same time
    // can leave Claude hearing silence, so we stay off until nobody else is recording.
    // Android only tells us that some recording exists, not whose it is or what it hears.
    private val recordingWatch = object : AudioManager.AudioRecordingCallback() {
        override fun onRecordingConfigChanged(configs: List<AudioRecordingConfiguration>) {
            onMicUsageChanged()
        }
    }
    private val resumeWhenMicFree = Runnable { resumeIfAllowed() }

    private val resumeAfterCooldown = Runnable {
        inCooldown = false
        resumeIfAllowed()
    }

    // USER_PRESENT can arrive a moment before the keyguard reports itself unlocked, so a
    // single check right after the broadcast isn't enough. Poll briefly while the screen is on.
    private var unlockChecks = 0
    private val unlockWatch = object : Runnable {
        override fun run() {
            if (isUnlocked()) {
                applySettings()
                resumeIfAllowed()
                return
            }
            val screenOn = getSystemService(PowerManager::class.java).isInteractive
            if (screenOn && ++unlockChecks < UNLOCK_CHECK_LIMIT) {
                main.postDelayed(this, UNLOCK_CHECK_INTERVAL_MS)
            }
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    main.removeCallbacks(unlockWatch)
                    onLockedChanged()
                }
                Intent.ACTION_POWER_CONNECTED, Intent.ACTION_POWER_DISCONNECTED -> onLockedChanged()
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> {
                    if (intent.action == Intent.ACTION_USER_PRESENT) device.stopFinding()
                    applySettings()
                    watchForUnlock()
                }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        settings = AppSettings(this)
        phrases = PhraseStore(this)
        device = DeviceActions(this)
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "heyclaude:listening")
            .apply { setReferenceCounted(false) }
        settings.onChanged(::applySettings)
        audio = getSystemService(AudioManager::class.java)
        audio.registerAudioRecordingCallback(recordingWatch, main)
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            settings.wantsListening = false
            stopSelf()
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_RECHECK) {
            // The UI is on screen, so the phone is certainly unlocked.
            if (engine != null) watchForUnlock() else stopSelf()
            return START_NOT_STICKY
        }

        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            ListenerState.setStatus(ListenerStatus.Error(ErrorReason.PERMISSION))
            stopSelf()
            return START_NOT_STICKY
        }

        try {
            ServiceCompat.startForeground(
                this, NOTIFICATION_ID, buildNotification(),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
            )
        } catch (e: Exception) {
            // Thrown when the start didn't come from the foreground (e.g. a restart by the system).
            Log.w(TAG, "Could not enter the foreground", e)
            ListenerState.setStatus(ListenerStatus.Stopped)
            stopSelf()
            return START_NOT_STICKY
        }

        if (engine == null && !loadEngine()) {
            stopSelf()
            return START_NOT_STICKY
        }
        applySettings()
        settings.wantsListening = true
        Notifications.cancelRestart(this)
        micFailures = 0
        background.execute { ShizukuBridge.prepare() }

        if (!receiverRegistered) {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
                addAction(Intent.ACTION_POWER_CONNECTED)
                addAction(Intent.ACTION_POWER_DISCONNECTED)
            }
            ContextCompat.registerReceiver(this, screenReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            receiverRegistered = true
        }

        if (mayListen()) resumeIfAllowed() else pause(ListenerStatus.PausedLocked)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        settings.onChanged(null)
        audio.unregisterAudioRecordingCallback(recordingWatch)
        if (receiverRegistered) unregisterReceiver(screenReceiver)
        receiverRegistered = false
        mic?.shutdown()
        mic = null
        wakeLock.release()
        device.close()
        background.shutdown()
        engine?.close()
        engine = null
        // Keep a startup error on screen; otherwise show that listening has stopped.
        if (ListenerState.status.value !is ListenerStatus.Error) {
            ListenerState.setStatus(ListenerStatus.Stopped)
        }
        super.onDestroy()
    }

    private fun loadEngine(): Boolean = try {
        val loaded = WakeWordEngine.load(this, settings.threshold, phrases.wakeWordProfile().load(), loadCommands())
        engine = loaded
        gate = SilenceGate(loaded.detector)
        ListenerState.setPhrases(loaded.phrases)
        mic = MicCapture(this, ::onChunk, ::onMicError)
        true
    } catch (e: ModelIntegrityException) {
        Log.e(TAG, "Model check failed", e)
        ListenerState.setStatus(ListenerStatus.Error(ErrorReason.MODELS, e.message))
        false
    } catch (e: Exception) {
        Log.e(TAG, "Could not load models", e)
        ListenerState.setStatus(ListenerStatus.Error(ErrorReason.MODELS, e.message))
        false
    }

    private fun loadCommands(): List<VoiceCommand> =
        phrases.all().mapNotNull { phrase ->
            phrases.profile(phrase).load()?.let { VoiceCommand(phrase.id, it, opensSomething = phrase.deviceAction == null) }
        }

    private fun applySettings() {
        // When a phrase can unlock the phone, only a close match with the owner's samples counts.
        val strict = settings.voiceUnlock && !isUnlocked()
        engine?.detector?.let {
            it.strictThreshold = if (strict) AppSettings.UNLOCK_THRESHOLD else null
            it.threshold = settings.threshold
            it.voiceThreshold = settings.voiceThreshold
            it.commandThreshold = settings.phraseThreshold
        }
        gate?.enabled = settings.batterySaver
    }

    /** Runs on the capture thread. */
    private fun onChunk(chunk: ShortArray) {
        val detector = engine?.detector ?: return
        micFailures = 0
        val hit = gate?.process(chunk)
        ListenerState.setLevel(detector.lastScore, detector.lastVoiceScore, detector.lastCommandScore)
        if (hit != null) main.post { onWakeWord(hit) }
    }

    private fun onWakeWord(hit: Detection) {
        val id = hit.wakeWordId
        if (inCooldown) return
        Log.i(TAG, "Detected $id")
        // Release the mic first so Claude can open it right away.
        pause(ListenerStatus.PausedCooldown)
        inCooldown = true
        val phrase = phrases.find(id)
        val deviceAction = phrase?.deviceAction
        val pauseMs = when (deviceAction) {
            null -> settings.cooldownSeconds * 1000L
            DeviceAction.FIND_PHONE -> DeviceActions.RING_MS
            else -> DEVICE_PAUSE_MS
        }
        main.postDelayed(resumeAfterCooldown, pauseMs)
        if (settings.vibrate) vibrate()
        if (deviceAction != null) {
            val worked = device.run(deviceAction)
            ListenerState.setLastHeard(LastHeard(phrase.text, worked))
            return
        }

        val locked = !isUnlocked()
        // The general model reacts to any voice, so it never unlocks anything.
        val mayUnlock = hit.score >= AppSettings.UNLOCK_THRESHOLD &&
            (phrase != null || id == WakeWordDetector.VOICE_ID)
        if (phrase != null) {
            background.execute {
                if (locked && !unlock(phrase.text, mayUnlock)) return@execute
                val result = PhraseRunner.run(this, phrase)
                Log.i(TAG, "Phrase result: $result")
                ListenerState.setLastHeard(LastHeard(phrase.text, result == PhraseResult.OPENED))
                // Without confirmation, leave something to tap in case nothing opened.
                if (result != PhraseResult.OPENED) Notifications.offerPhrase(this, phrase)
            }
            return
        }
        val method = settings.launchMethod
        background.execute {
            if (locked && !unlock("Hey Claude", mayUnlock)) return@execute
            val result = ClaudeLauncher.launch(this, method)
            Log.i(TAG, "Launch result: $result")
            ListenerState.setLastHeard(LastHeard("Hey Claude", result == LaunchResult.OPENED_VOICE))
            when (result) {
                LaunchResult.OPENED_VOICE -> shizukuReminderShown = false
                LaunchResult.OPENED_TEXT -> remindAboutShizuku(method)
                LaunchResult.BLOCKED, LaunchResult.FAILED -> Notifications.offerClaude(this)
            }
        }
    }

    private fun unlock(heard: String, mayUnlock: Boolean): Boolean {
        val unlocked = Unlocker(this, settings).unlock(mayUnlock)
        if (unlocked) Thread.sleep(UNLOCK_SETTLE_MS) else ListenerState.setLastHeard(LastHeard(heard, false))
        return unlocked
    }

    /** Says once why Claude opened in text chat although voice mode was chosen. */
    private fun remindAboutShizuku(method: LaunchMethod) {
        if (method != LaunchMethod.ASSIST_KEY || shizukuReminderShown) return
        shizukuReminderShown = true
        Notifications.shizukuStopped(this)
    }

    private fun vibrate() {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(VibratorManager::class.java).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Vibrator::class.java)
        }
        vibrator.vibrate(VibrationEffect.createOneShot(40, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    private fun onMicError(error: Throwable) {
        Log.e(TAG, "Microphone error", error)
        main.post {
            val capture = mic ?: return@post
            // Frees the recorder; without this the microphone would stay taken.
            capture.stop()
            if (error !is SecurityException && micFailures < MIC_RETRY_LIMIT) {
                val delay = MIC_RETRY_BASE_MS shl micFailures++
                ListenerState.setStatus(ListenerStatus.RetryingMic)
                main.removeCallbacks(retryMic)
                main.postDelayed(retryMic, delay)
            } else {
                ListenerState.setStatus(ListenerStatus.Error(ErrorReason.MICROPHONE, error.message))
            }
        }
    }

    private fun pause(status: ListenerStatus) {
        mic?.stop()
        updateWakeLock()
        main.removeCallbacks(retryMic)
        if (status == ListenerStatus.PausedLocked) {
            // Locking the screen cancels any cooldown; unlocking starts fresh.
            main.removeCallbacks(resumeAfterCooldown)
            inCooldown = false
        }
        ListenerState.setStatus(status)
    }

    private fun watchForUnlock() {
        unlockChecks = 0
        main.removeCallbacks(unlockWatch)
        main.post(unlockWatch)
    }

    private fun othersRecording(): Boolean {
        val own = mic?.sessionId ?: -1
        return audio.activeRecordingConfigurations.any { it.clientAudioSessionId != own }
    }

    private fun onMicUsageChanged() {
        val capture = mic ?: return
        if (othersRecording()) {
            main.removeCallbacks(resumeWhenMicFree)
            if (capture.isRunning) pause(ListenerStatus.PausedMicBusy)
        } else if (ListenerState.status.value == ListenerStatus.PausedMicBusy) {
            // Wait a little: voice apps often release the mic briefly between turns.
            main.removeCallbacks(resumeWhenMicFree)
            main.postDelayed(resumeWhenMicFree, MIC_FREE_DELAY_MS)
        }
    }

    private fun resumeIfAllowed() {
        if (inCooldown) return
        if (!mayListen()) {
            ListenerState.setStatus(ListenerStatus.PausedLocked)
            return
        }
        val capture = mic ?: return
        if (capture.isRunning) return
        if (othersRecording()) {
            ListenerState.setStatus(ListenerStatus.PausedMicBusy)
            return
        }
        applySettings()
        gate?.reset()
        capture.start()
        updateWakeLock()
        if (capture.isRunning) ListenerState.setStatus(ListenerStatus.Listening)
    }

    /** The screen went off, or the charger was plugged in or removed. */
    private fun onLockedChanged() {
        applySettings()
        when {
            !mayListen() -> pause(ListenerStatus.PausedLocked)
            mic?.isRunning == true -> updateWakeLock()
            ListenerState.status.value == ListenerStatus.PausedLocked -> resumeIfAllowed()
        }
    }

    private fun mayListen(): Boolean = isUnlocked() || when (settings.lockedListening) {
        LockedListening.OFF -> false
        LockedListening.CHARGING -> isPluggedIn()
        LockedListening.ALWAYS -> true
    }

    private fun isPluggedIn(): Boolean =
        (registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0

    /** With the screen off, the processor would sleep and stop reading audio. */
    private fun updateWakeLock() {
        val needed = mic?.isRunning == true && !isUnlocked()
        if (needed && !wakeLock.isHeld) {
            @Suppress("WakelockTimeout") // Released when listening pauses or stops.
            wakeLock.acquire()
        } else if (!needed && wakeLock.isHeld) {
            wakeLock.release()
        }
    }

    private fun isUnlocked(): Boolean {
        val power = getSystemService(PowerManager::class.java)
        val keyguard = getSystemService(KeyguardManager::class.java)
        return power.isInteractive && !keyguard.isKeyguardLocked
    }

    private fun createChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID, getString(R.string.notification_channel), NotificationManager.IMPORTANCE_LOW,
        ).apply { setShowBadge(false) }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, ListenerService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(getString(R.string.notification_text))
            .setContentIntent(open)
            .addAction(0, getString(R.string.action_stop), stop)
            .setOngoing(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    companion object {
        private const val TAG = "ListenerService"
        private const val CHANNEL_ID = "listening"
        private const val NOTIFICATION_ID = 1
        private const val ACTION_STOP = "io.github.serifdrms.heyclaude.action.STOP"
        private const val ACTION_RECHECK = "io.github.serifdrms.heyclaude.action.RECHECK"
        private const val UNLOCK_CHECK_INTERVAL_MS = 500L
        private const val UNLOCK_CHECK_LIMIT = 120 // one minute of polling at most
        private const val DEVICE_PAUSE_MS = 3_000L
        private const val UNLOCK_SETTLE_MS = 500L
        private const val MIC_FREE_DELAY_MS = 4_000L
        private const val MIC_RETRY_BASE_MS = 2_000L
        private const val MIC_RETRY_LIMIT = 5 // 2, 4, 8, 16 and 32 seconds

        /** Must be called while the app is on screen. */
        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, ListenerService::class.java))
        }

        /** Asks a running service to look at the lock state again. Call while the UI is visible. */
        fun recheck(context: Context) {
            context.startService(Intent(context, ListenerService::class.java).setAction(ACTION_RECHECK))
        }

        /** Stops because the user asked; there is no reminder after a reboot. */
        fun stop(context: Context) {
            AppSettings(context).wantsListening = false
            context.stopService(Intent(context, ListenerService::class.java))
        }
    }
}
