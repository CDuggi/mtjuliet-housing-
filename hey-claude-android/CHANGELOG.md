# Changelog

## 0.5.1 (modified copy)

- Phrases open apps through Shizuku first, so they no longer need "Display over other apps".
- The status card shows the last phrase heard and how close the latest speech came.
- The match needed for phrases can be adjusted, and starts at 78% instead of 82%.

## 0.5.0 (modified copy)

- Added your own phrases, learned from your voice: each one starts Google Maps navigation or opens an app. "Take me home" is included.
- Retries the Shizuku helper once before falling back, and says when Shizuku is running but not responding.

## 0.4.0 (modified copy)

- Added voice samples ("Teach it your voice"), a silence gate, a Quick Settings tile, a reminder after reboots, vibration, and notifications when Claude can't be opened in voice mode.
- Fixed the recorder staying open after a microphone error; errors are now retried.
- Added a default assistant check and OnePlus battery instructions.
- Lowered the default trigger threshold to 30%.

## 0.3.1

- Doesn't reopen the microphone while another app (such as Claude's voice mode) is recording, and steps aside immediately if one starts. Fixes Claude not hearing you after the first reply.

## 0.3.0

- Bundled the "Hey Claude" wake word model.

## 0.2.1

- Fixed listening sometimes not resuming after the screen had been locked for a few minutes.

## 0.2.0

- Opens Claude in voice mode by pressing the assistant key through Shizuku.
- Falls back to Claude's text chat when Shizuku isn't available.

## 0.1.0

- First version: on-device wake word detection with openWakeWord models in Kotlin, foreground service, pause on screen lock.
