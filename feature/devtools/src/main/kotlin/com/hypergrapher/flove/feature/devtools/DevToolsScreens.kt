package com.hypergrapher.flove.feature.devtools

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FlovePill
import com.hypergrapher.flove.core.designsystem.FlovePillTone
import com.hypergrapher.flove.core.designsystem.FloveSwitch
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FloveTopBar
import com.hypergrapher.flove.core.designsystem.ListGroup
import com.hypergrapher.flove.core.designsystem.ListRow
import com.hypergrapher.flove.core.designsystem.isScrolledPastTopBarThreshold
import com.hypergrapher.flove.core.model.PremiumSource
import com.hypergrapher.flove.core.designsystem.R as DesignR

/** What DevTools can do; the overlay wires it, screenshot tests wire nothing. */
class DevToolsActions(
    val onClose: () -> Unit = {},
    val onSetTestPremium: (Boolean) -> Unit = {},
    val onOpenTestPartner: () -> Unit = {},
    val onOpenGallery: () -> Unit = {},
    val onOpenAppInfo: () -> Unit = {},
    val onOpenLogs: () -> Unit = {},
    val onSendTestPush: () -> Unit = {},
)

/** The DevTools list (docs/design/04-screens.md): test premium, test partner, gallery, app info, logs. Testers only. */
@Composable
fun DevToolsContent(
    state: DevToolsUiState,
    actions: DevToolsActions,
    modifier: Modifier = Modifier,
) {
    val spacing = FloveTheme.spacing
    val scroll = rememberScrollState()
    val on = state.premium.source == PremiumSource.Test
    val locked = state.premium.source == PremiumSource.Play
    Column(modifier.fillMaxSize().navigationBarsPadding()) {
        FloveTopBar(
            title = stringResource(R.string.devtools_title),
            scrolled = scroll.isScrolledPastTopBarThreshold(),
            onBack = actions.onClose,
        )
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(scroll)
                .padding(horizontal = spacing.screen, vertical = spacing.s3),
            verticalArrangement = Arrangement.spacedBy(spacing.s4),
        ) {
            Text(stringResource(R.string.devtools_intro), style = FloveTheme.type.body, color = FloveTheme.colors.text2)
            ListGroup {
                ListRow(
                    title = stringResource(R.string.devtools_premium),
                    subtitle =
                        stringResource(
                            when {
                                locked -> R.string.devtools_premium_play
                                on -> R.string.devtools_premium_on
                                else -> R.string.devtools_premium_off
                            },
                        ),
                    icon = FloveIcons.Crown,
                    divider = false,
                    trailing = {
                        FloveSwitch(
                            checked = on,
                            onCheckedChange = actions.onSetTestPremium,
                            enabled = !state.busy && !locked,
                        )
                    },
                )
            }
            state.error?.let { Text(stringResource(errorText(it)), style = FloveTheme.type.small, color = FloveTheme.colors.error) }
            PushRows(state, actions)
            ListGroup {
                ListRow(
                    title = stringResource(R.string.test_partner_title),
                    subtitle = stringResource(R.string.devtools_test_partner_hint),
                    icon = FloveIcons.HeartHandshake,
                    onClick = actions.onOpenTestPartner,
                )
                ListRow(
                    title = stringResource(R.string.devtools_gallery),
                    subtitle = stringResource(R.string.devtools_gallery_hint),
                    icon = FloveIcons.LayoutGrid,
                    onClick = actions.onOpenGallery,
                )
                ListRow(
                    title = stringResource(R.string.devtools_app_info),
                    icon = FloveIcons.CircleAlert,
                    onClick = actions.onOpenAppInfo,
                )
                ListRow(
                    title = stringResource(R.string.devtools_logs),
                    icon = FloveIcons.FileText,
                    divider = false,
                    onClick = actions.onOpenLogs,
                )
            }
        }
    }
}

/** The push rows: whether this phone has a token, and a test push to the account's own devices. */
@Composable
private fun PushRows(
    state: DevToolsUiState,
    actions: DevToolsActions,
) {
    ListGroup {
        ListRow(
            title = stringResource(R.string.devtools_push_token),
            subtitle = if (state.pushConfigured) null else stringResource(R.string.devtools_push_not_configured),
            icon = FloveIcons.Bell,
            divider = true,
            trailing = {
                Text(
                    stringResource(if (state.pushToken == true) R.string.devtools_push_yes else R.string.devtools_push_no),
                    style = FloveTheme.type.small,
                    color = FloveTheme.colors.text2,
                )
            },
        )
        ListRow(
            title = stringResource(R.string.devtools_push_server),
            subtitle = stringResource(R.string.devtools_push_server_hint),
            icon = FloveIcons.Bell,
            divider = true,
            trailing = {
                Text(
                    state.serverDevices?.toString().orEmpty(),
                    style = FloveTheme.type.small,
                    color = FloveTheme.colors.text2,
                )
            },
        )
        ListRow(
            title = stringResource(R.string.devtools_push_test),
            subtitle =
                state.testPushDevices?.let { stringResource(R.string.devtools_push_test_result, it) },
            icon = FloveIcons.BellRing,
            divider = false,
            onClick = if (state.pushConfigured) actions.onSendTestPush else null,
        )
    }
}

private fun errorText(error: FloveError): Int =
    when (error) {
        FloveError.Forbidden -> R.string.test_partner_error_forbidden
        FloveError.Network -> DesignR.string.error_network
        else -> DesignR.string.error_generic
    }

/** What the app info screen shows. Never a key or a token. */
data class AppInfo(
    val version: String,
    val buildType: String,
    val packageName: String,
    val androidSdk: Int,
    val backendHost: String,
    val pushConfigured: Boolean,
)

@Composable
fun AppInfoContent(
    info: AppInfo,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = FloveTheme.spacing
    val scroll = rememberScrollState()
    Column(modifier.fillMaxSize().navigationBarsPadding()) {
        FloveTopBar(
            title = stringResource(R.string.devtools_app_info),
            scrolled = scroll.isScrolledPastTopBarThreshold(),
            onBack = onBack,
        )
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(scroll)
                .padding(horizontal = spacing.screen, vertical = spacing.s3),
            verticalArrangement = Arrangement.spacedBy(spacing.s4),
        ) {
            ListGroup {
                InfoRow(stringResource(R.string.devtools_info_version), info.version)
                InfoRow(stringResource(R.string.devtools_info_build), info.buildType)
                InfoRow(stringResource(R.string.devtools_info_package), info.packageName)
                InfoRow(stringResource(R.string.devtools_info_android), "API ${info.androidSdk}")
                InfoRow(
                    stringResource(R.string.devtools_info_backend),
                    info.backendHost.ifBlank { stringResource(R.string.devtools_info_none) },
                )
                InfoRow(
                    stringResource(R.string.devtools_info_push),
                    stringResource(if (info.pushConfigured) R.string.devtools_info_yes else R.string.devtools_info_push_not_yet),
                    divider = false,
                )
            }
        }
    }
}

@Composable
private fun InfoRow(
    title: String,
    value: String,
    divider: Boolean = true,
) {
    ListRow(
        title = title,
        divider = divider,
        trailing = {
            Text(value, style = FloveTheme.type.small, color = FloveTheme.colors.text2)
        },
    )
}

/** The recent log lines of [com.hypergrapher.flove.core.common.FloveLog], newest first, with a copy button. */
@Composable
fun LogsContent(
    lines: List<String>,
    onBack: () -> Unit,
    onCopy: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = FloveTheme.spacing
    Column(modifier.fillMaxSize().navigationBarsPadding()) {
        FloveTopBar(title = stringResource(R.string.devtools_logs), onBack = onBack)
        Column(
            Modifier.padding(horizontal = spacing.screen, vertical = spacing.s2),
            verticalArrangement = Arrangement.spacedBy(spacing.s2),
        ) {
            Text(stringResource(R.string.devtools_logs_hint), style = FloveTheme.type.small, color = FloveTheme.colors.text2)
            FlovePill(stringResource(R.string.devtools_logs_count, lines.size), tone = FlovePillTone.Neutral)
            FloveButton(
                text = stringResource(R.string.devtools_logs_copy),
                onClick = onCopy,
                modifier = Modifier.fillMaxWidth(),
                variant = FloveButtonVariant.Tonal,
                enabled = lines.isNotEmpty(),
            )
            FloveButton(
                text = stringResource(R.string.devtools_logs_clear),
                onClick = onClear,
                modifier = Modifier.fillMaxWidth(),
                variant = FloveButtonVariant.Ghost,
                enabled = lines.isNotEmpty(),
            )
        }
        if (lines.isEmpty()) {
            Text(
                stringResource(R.string.devtools_logs_empty),
                style = FloveTheme.type.body,
                color = FloveTheme.colors.text3,
                modifier = Modifier.padding(spacing.screen),
            )
        } else {
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth().background(FloveTheme.colors.bg2),
                contentPadding =
                    androidx.compose.foundation.layout
                        .PaddingValues(spacing.s3),
                verticalArrangement = Arrangement.spacedBy(spacing.s1),
            ) {
                items(lines) { line ->
                    Text(line, style = FloveTheme.type.caption, color = FloveTheme.colors.text2, fontFamily = FontFamily.Monospace)
                }
            }
        }
    }
}
