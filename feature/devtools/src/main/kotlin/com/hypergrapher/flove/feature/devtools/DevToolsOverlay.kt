package com.hypergrapher.flove.feature.devtools

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypergrapher.flove.core.common.FloveLog
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.ui.DevToolsEntry
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

/** DevTools for testers in dev builds, opened from Settings and shown over whatever screen is up. */
@Singleton
class DevToolsOverlayEntry
    @Inject
    constructor() : DevToolsEntry {
        /** Counts the requests from Settings; the overlay opens on each new one. */
        private val requests = MutableStateFlow(0)

        override fun open() = requests.update { it + 1 }

        @Composable
        override fun Overlay() = Overlay(hiltViewModel()) { hiltViewModel() }

        /** [Overlay] with the view models handed in, so a test can show it without Hilt. */
        @Composable
        internal fun Overlay(
            viewModel: TestPartnerViewModel,
            devToolsViewModel: @Composable () -> DevToolsViewModel,
        ) {
            val state by viewModel.state.collectAsStateWithLifecycle()
            var open by rememberSaveable { mutableStateOf(false) }
            val asked by requests.collectAsStateWithLifecycle()
            var seen by rememberSaveable { mutableIntStateOf(0) }
            LaunchedEffect(asked) {
                // A request is answered now or forgotten: DevTools never opens later by itself (review M2).
                if (asked > seen && state.isTester) {
                    viewModel.refresh()
                    open = true
                }
                seen = asked
            }
            LaunchedEffect(state.signedOut) { if (state.signedOut) open = false }
            if (!state.isTester) return
            if (open) {
                Dialog(
                    onDismissRequest = { open = false },
                    properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
                ) {
                    Box(Modifier.fillMaxSize().background(FloveTheme.colors.bg)) {
                        DevToolsHost(
                            devViewModel = devToolsViewModel(),
                            testPartner = state,
                            testPartnerViewModel = viewModel,
                            onClose = {
                                viewModel.dismissMessage()
                                open = false
                            },
                        )
                    }
                }
            }
        }
    }

private enum class DevScreen { Main, TestPartner, AppInfo, Logs }

/** DevTools and the screens under it; Back goes up one level, then closes. */
@Composable
private fun DevToolsHost(
    devViewModel: DevToolsViewModel,
    testPartner: TestPartnerUiState,
    testPartnerViewModel: TestPartnerViewModel,
    onClose: () -> Unit,
) {
    val dev by devViewModel.state.collectAsStateWithLifecycle()
    var screen by rememberSaveable { mutableStateOf(DevScreen.Main) }
    val context = LocalContext.current
    var logs by remember { mutableStateOf(FloveLog.snapshot().asReversed()) }
    BackHandler(enabled = screen != DevScreen.Main) { screen = DevScreen.Main }
    when (screen) {
        DevScreen.Main -> {
            DevToolsContent(
                state = dev,
                actions =
                    DevToolsActions(
                        onClose = onClose,
                        onSetTestPremium = devViewModel::setTestPremium,
                        onOpenTestPartner = { screen = DevScreen.TestPartner },
                        onOpenGallery = { context.startActivity(Intent(context, GalleryActivity::class.java)) },
                        onOpenAppInfo = { screen = DevScreen.AppInfo },
                        onOpenLogs = {
                            logs = FloveLog.snapshot().asReversed()
                            screen = DevScreen.Logs
                        },
                        onSendTestPush = devViewModel::sendTestPush,
                    ),
            )
        }

        DevScreen.TestPartner -> {
            TestPartnerContent(
                state = testPartner,
                actions =
                    TestPartnerActions(
                        onCreate = testPartnerViewModel::create,
                        onAct = testPartnerViewModel::act,
                        onDoEverything = testPartnerViewModel::doEverything,
                        onNewDayPush = testPartnerViewModel::newDayPush,
                        onAskRemove = testPartnerViewModel::askRemove,
                        onConfirmRemove = testPartnerViewModel::remove,
                        onCancelRemove = testPartnerViewModel::cancelRemove,
                        onRetry = testPartnerViewModel::refresh,
                        onClose = {
                            testPartnerViewModel.dismissMessage()
                            screen = DevScreen.Main
                        },
                    ),
            )
        }

        DevScreen.AppInfo -> {
            AppInfoContent(
                info = appInfo(context, dev.backendHost, dev.pushConfigured),
                onBack = { screen = DevScreen.Main },
            )
        }

        DevScreen.Logs -> {
            LogsContent(
                lines = logs,
                onBack = { screen = DevScreen.Main },
                onCopy = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("Flove log", logs.asReversed().joinToString("\n")))
                },
                onClear = {
                    FloveLog.clear()
                    logs = emptyList()
                },
            )
        }
    }
}

private fun appInfo(
    context: Context,
    backendHost: String,
    pushConfigured: Boolean,
): AppInfo {
    val info = context.packageManager.getPackageInfo(context.packageName, 0)
    // H6: PackageInfo.longVersionCode needs API 28; the compat helper also works on Android 8.
    val code =
        androidx.core.content.pm.PackageInfoCompat
            .getLongVersionCode(info)
    val debuggable = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
    return AppInfo(
        version = "${info.versionName.orEmpty()} ($code)",
        buildType = if (debuggable) "debug" else "release",
        packageName = context.packageName,
        androidSdk = Build.VERSION.SDK_INT,
        backendHost = backendHost,
        pushConfigured = pushConfigured,
    )
}

@Module
@InstallIn(SingletonComponent::class)
abstract class DevToolsBindingsModule {
    @Binds
    @IntoSet
    abstract fun overlay(entry: DevToolsOverlayEntry): DevToolsEntry
}
