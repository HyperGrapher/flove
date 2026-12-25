package com.hypergrapher.flove

import android.content.Intent
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.hypergrapher.flove.core.data.SpotifyAccountRepository
import com.hypergrapher.flove.core.designsystem.AnimationsSetting
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.LocalAnimationsEnabled
import com.hypergrapher.flove.core.location.LiveReporter
import com.hypergrapher.flove.core.model.InviteCodes
import com.hypergrapher.flove.core.notifications.NotificationChannels
import com.hypergrapher.flove.core.notifications.PendingOpen
import com.hypergrapher.flove.core.notifications.PushTokenRegistrar
import com.hypergrapher.flove.core.notifications.VisibleScreens
import com.hypergrapher.flove.core.ui.DevToolsEntry
import com.hypergrapher.flove.start.AppStartState
import com.hypergrapher.flove.start.AppStartViewModel
import com.hypergrapher.flove.widget.WidgetRefresher
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

// AppCompatActivity (not ComponentActivity) so per-app languages work on API 26-32 (the switch is in Settings).
@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    private val startViewModel: AppStartViewModel by viewModels()

    private val sharedSong: SharedSongViewModel by viewModels()

    private val animations by lazy { AnimationsSetting(contentResolver) }

    /** Empty in a build without `feature:devtools` (the Play build). */
    @Inject lateinit var devTools: Set<@JvmSuppressWildcards DevToolsEntry>

    @Inject lateinit var pendingOpen: PendingOpen

    @Inject lateinit var visibleScreens: VisibleScreens

    @Inject lateinit var pushRegistrar: dagger.Lazy<PushTokenRegistrar>

    @Inject lateinit var liveReporter: dagger.Lazy<LiveReporter>

    @Inject lateinit var spotifyAccount: dagger.Lazy<SpotifyAccountRepository>

    @Inject lateinit var widgets: dagger.Lazy<WidgetRefresher>

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen().setKeepOnScreenCondition { startViewModel.state.value is AppStartState.Loading }
        super.onCreate(savedInstanceState)
        pushRegistrar.get().start()
        liveReporter.get().start()
        widgets.get().start()
        // the names of the channels follow the language setting, which creates this activity again
        NotificationChannels.create(this)
        // Dark app: transparent bars with light icons on every API level.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        // L10: after a rotation the intent is the old one; a used code must not come back
        if (savedInstanceState == null) {
            handleInviteLink(intent)
            handleOpenLink(intent)
            handleSharedSong(intent)
            handleSpotifyAnswer(intent)
        }
        setContent {
            // review M19 M3: "Remove animations" turned on or off while Flove is open takes effect at once
            CompositionLocalProvider(LocalAnimationsEnabled provides animations.enabled) {
                FloveTheme {
                    FloveApp(startViewModel, devTools, pendingOpen, visibleScreens)
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        animations.start()
    }

    override fun onStop() {
        animations.stop()
        super.onStop()
    }

    // singleTop: a tapped invite link reaches the running activity here.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleInviteLink(intent)
        handleOpenLink(intent)
        handleSharedSong(intent)
        handleSpotifyAnswer(intent)
    }

    /** From [ShareSongActivity]: kept until there is a partner to send it to. */
    private fun handleSharedSong(intent: Intent?) {
        SharedSong.read(intent)?.let(sharedSong::remember)
    }

    /** From [SpotifyAnswerActivity]: the repository knows whether this phone asked for it. */
    private fun handleSpotifyAnswer(intent: Intent?) {
        if (intent?.action != SpotifyAnswerActivity.ACTION) return
        spotifyAccount.get().answer(
            state = intent.getStringExtra(SpotifyAnswerActivity.STATE),
            code = intent.getStringExtra(SpotifyAnswerActivity.CODE),
            error = intent.getStringExtra(SpotifyAnswerActivity.ERROR),
        )
    }

    /** A tapped notification: the target is opened by the app's navigation once it is on the main screens. */
    private fun handleOpenLink(intent: Intent?) {
        val uri = intent?.data ?: return
        if (uri.scheme == "flove" && uri.host == "open") pendingOpen.offer(uri.toString())
    }

    private fun handleInviteLink(intent: Intent?) {
        val uri = intent?.data ?: return
        InviteCodes.fromLink(uri.scheme, uri.host, uri.path)?.let(startViewModel::onInviteLink)
    }
}
