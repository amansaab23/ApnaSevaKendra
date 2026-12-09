package com.asglobal.jarvis

import android.content.Context
import com.openwakeword.OpenWakeWord

/**
 * Local-only "Hey Jarvis" keyword detector.
 * Audio is processed on-device; no microphone audio is sent to the cloud.
 */
class WakeWordEngine(
    context: Context,
    private val onWake: Runnable
) {
    private val threshold = 0.65f
    private val detector = OpenWakeWord.Builder(context.applicationContext)
        .setModel(OpenWakeWord.BuiltInModel.HEY_JARVIS)
        .setThreshold(threshold)
        .setDebounceMs(3500L)
        .build()

    @Volatile private var active = false

    @Synchronized
    fun start() {
        if (active) return
        active = true
        detector.start { score ->
            if (score >= threshold && active) {
                active = false
                detector.stop()
                onWake.run()
            }
        }
    }

    @Synchronized
    fun pause() {
        if (!active) return
        active = false
        detector.stop()
    }

    @Synchronized
    fun resume() {
        start()
    }

    @Synchronized
    fun release() {
        active = false
        detector.stop()
        detector.release()
    }
}
