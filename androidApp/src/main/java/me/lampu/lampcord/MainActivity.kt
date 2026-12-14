package me.lampu.lampcord

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.animation.DecelerateInterpolator
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import me.lampu.lampcord.shared.oauth.OAuthAuthorizationHandler
import me.lampu.lampcord.shared.oauth.OAuthRequestSource
import me.lampu.lampcord.shared.state.ChannelNavigator
import me.lampu.lampcord.shared.state.DiscordLinkHandler
import me.lampu.lampcord.shared.state.NavigationStore
import me.lampu.lampcord.shared.ui.App
import me.lampu.lampcord.shared.ui.StartupGate
import org.koin.core.context.GlobalContext

open class MainActivity : ComponentActivity() {

    protected open val isBubble: Boolean = false

    private val requestNotificationsPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Must run before super.onCreate: it swaps the launch theme for the app theme.
        if (!isBubble) installStartupSplash()
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        super.onCreate(savedInstanceState)
        requestNotificationsPermissionIfNeeded()
        setContent {
            App(onExitApp = ::finish)
        }
        handleNotificationIntent(intent)
        handleDeepLink(intent)
    }

    /**
     * Keeps the launcher-icon splash up until the first real screen (chat with its messages,
     * login or onboarding) has drawn, capped at [SPLASH_MAX_HOLD_MS], then fades it out. When the
     * process is already warm the app is ready and nothing is held.
     */
    private fun installStartupSplash() {
        val splash = installSplashScreen()
        if (StartupGate.isReady) return
        val shownAt = SystemClock.uptimeMillis()
        StartupGate.holdingSplash = true
        splash.setKeepOnScreenCondition {
            val hold = !StartupGate.isReady && SystemClock.uptimeMillis() - shownAt < SPLASH_MAX_HOLD_MS
            if (!hold) StartupGate.holdingSplash = false
            hold
        }
        splash.setOnExitAnimationListener { provider ->
            StartupGate.holdingSplash = false
            runCatching {
                provider.iconView.animate()
                    .scaleX(1.08f).scaleY(1.08f)
                    .setDuration(SPLASH_EXIT_MS)
                    .start()
            }
            provider.view.animate()
                .alpha(0f)
                .setDuration(SPLASH_EXIT_MS)
                .setInterpolator(DecelerateInterpolator())
                .withEndAction { provider.remove() }
                .start()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationIntent(intent)
        handleDeepLink(intent)
    }

    override fun onResume() {
        super.onResume()
        GlobalContext.get().get<NavigationStore>().isBubble = isBubble
        me.lampu.lampcord.shared.update.AndroidUpdateInstallManager.setForegroundActivity(this, true)
    }

    override fun onPause() {
        me.lampu.lampcord.shared.update.AndroidUpdateInstallManager.setForegroundActivity(this, false)
        super.onPause()
    }

    private fun requestNotificationsPermissionIfNeeded() {
        if (isBubble) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            if (granted != PackageManager.PERMISSION_GRANTED) {
                requestNotificationsPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private fun handleNotificationIntent(intent: Intent?) {
        if (intent == null) return
        val channelId = intent.getStringExtra(NotificationHelper.EXTRA_CHANNEL_ID) ?: return
        val guildId = intent.getStringExtra(NotificationHelper.EXTRA_GUILD_ID)
        intent.removeExtra(NotificationHelper.EXTRA_CHANNEL_ID)
        intent.removeExtra(NotificationHelper.EXTRA_GUILD_ID)

        val navigator = GlobalContext.get().get<ChannelNavigator>()
        navigator.navigateToChannel(channelId, guildId)
    }
    private fun handleDeepLink(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW) return
        val data = intent.data ?: return
        val koin = GlobalContext.get()
        if (koin.get<OAuthAuthorizationHandler>()
                .handleIncomingUrl(data.toString(), OAuthRequestSource.ANDROID_DEEPLINK)
        ) {
            intent.data = null
            return
        }
        if (koin.get<DiscordLinkHandler>().open(data.toString())) {
            intent.data = null
        }
    }

    private companion object {
        const val SPLASH_MAX_HOLD_MS = 2_500L
        const val SPLASH_EXIT_MS = 200L
    }
}
