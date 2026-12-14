package me.lampu.lampcord.shared.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.concurrent.Volatile

/**
 * Lets a platform launch screen (the Android splash) stay up until the first real screen has
 * drawn, so the connecting placeholder is never seen. Platforms without one never set
 * [holdingSplash], and the UI behaves as before.
 */
object StartupGate {
    /** True while a launch screen covers the app; the UI then skips its own loading spinner. */
    var holdingSplash by mutableStateOf(false)

    /** Set once the first real screen (chat, login or onboarding) has drawn. Never reset. */
    @Volatile
    var isReady: Boolean = false
        private set

    fun markReady() {
        isReady = true
    }
}
