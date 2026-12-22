package com.cantuccini.sidebar

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper

/**
 * Transparent foreground trampoline that invokes the official public Activity.showAssist(Bundle) API,
 * triggering the system VoiceInteractionSession (Gemini floating overlay) without root, Shizuku,
 * AccessibilityService, or simulated gestures.
 */
class AssistTrampolineActivity : Activity() {

    private val handler = Handler(Looper.getMainLooper())
    private var triggered = false
    private val safetyFinishRunnable = Runnable {
        if (!isFinishing) {
            finish()
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Safety net so this invisible trampoline can never linger on screen
        handler.postDelayed(safetyFinishRunnable, 1500L)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && !triggered) {
            triggered = true
            val shown = try {
                showAssist(Bundle())
            } catch (_: Exception) {
                false
            }
            if (!shown) {
                ActionExecutor.launchAssistantFallback(applicationContext)
                finishNow()
            }
        }
    }

    override fun onPause() {
        super.onPause()
        if (triggered) {
            finishNow()
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(safetyFinishRunnable)
        super.onDestroy()
    }

    private fun finishNow() {
        handler.removeCallbacks(safetyFinishRunnable)
        if (!isFinishing) {
            finish()
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }
}
