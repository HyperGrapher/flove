package com.hypergrapher.flove.feature.settings

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.core.content.pm.PackageInfoCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import com.hypergrapher.flove.core.data.AppLanguage
import com.hypergrapher.flove.core.designsystem.Avatar
import com.hypergrapher.flove.core.designsystem.AvatarSize
import com.hypergrapher.flove.core.designsystem.AvatarTone
import com.hypergrapher.flove.core.designsystem.FloveBottomSheet
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveCardVariant
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.ListGroup
import com.hypergrapher.flove.core.designsystem.ListRow
import com.hypergrapher.flove.core.designsystem.SectionHeader
import com.hypergrapher.flove.core.designsystem.SegmentedControl
import com.hypergrapher.flove.core.designsystem.cardIn
import com.hypergrapher.flove.core.designsystem.color
import com.hypergrapher.flove.core.designsystem.toAvatarImage
import com.hypergrapher.flove.core.model.ActivityType
import com.hypergrapher.flove.core.model.nav.CoupleSettingsKey
import com.hypergrapher.flove.core.model.nav.DeleteAccountKey
import com.hypergrapher.flove.core.model.nav.ExportKey
import com.hypergrapher.flove.core.model.nav.HiddenEventsKey
import com.hypergrapher.flove.core.model.nav.LegalKey
import com.hypergrapher.flove.core.model.nav.LicencesKey
import com.hypergrapher.flove.core.model.nav.MusicSettingsKey
import com.hypergrapher.flove.core.model.nav.NotificationSettingsKey
import com.hypergrapher.flove.core.model.nav.PremiumKey
import com.hypergrapher.flove.core.model.nav.ProfileEditKey
import com.hypergrapher.flove.core.model.nav.UnpairKey
import com.hypergrapher.flove.core.model.nav.WidgetsKey
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

data class SettingsActions(
    val onBack: () -> Unit = {},
    val onOpen: (NavKey) -> Unit = {},
    val onLanguage: (AppLanguage) -> Unit = {},
    val onDeveloper: () -> Unit = {},
    val onSignOut: () -> Unit = {},
)

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpen: (NavKey) -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val version = remember(context) { versionText(context) }
    SettingsContent(
        state,
        version,
        SettingsActions(onBack, onOpen, viewModel::chooseLanguage, viewModel::openDevTools, viewModel::signOut),
    )
}

/** The page without its view model (mockup 19-settings.html). */
@Composable
fun SettingsContent(
    state: SettingsUiState,
    version: String,
    actions: SettingsActions,
) {
    var askSignOut by rememberSaveable { mutableStateOf(false) }
    SettingsPage(stringResource(R.string.settings_title), actions.onBack) {
        MeCard(state, Modifier.cardIn(0)) { actions.onOpen(ProfileEditKey) }
        if (state.couple != null) {
            PremiumRow(state.premium, Modifier.cardIn(1)) { actions.onOpen(PremiumKey()) }
            CoupleGroup(state.couple, actions.onOpen, Modifier.cardIn(2))
        }
        AppGroup(state, actions, Modifier.cardIn(FIRST_GROUP))
        AccountGroup(state.couple?.partnerName, actions.onOpen, Modifier.cardIn(FIRST_GROUP + 1)) { askSignOut = true }
        AboutGroup(state.developer, actions, Modifier.cardIn(FIRST_GROUP + 2))
        Text(
            version,
            Modifier.fillMaxWidth().padding(top = FloveTheme.spacing.s3),
            style = FloveTheme.type.caption,
            color = FloveTheme.colors.text3,
            textAlign = TextAlign.Center,
        )
    }
    if (askSignOut) {
        FloveBottomSheet(onDismiss = { askSignOut = false }) {
            SignOutContent(state.signingOut, actions.onSignOut) { askSignOut = false }
        }
    }
}

@Composable
private fun MeCard(
    state: SettingsUiState,
    modifier: Modifier,
    onEdit: () -> Unit,
) {
    FloveCard(modifier.fillMaxWidth(), variant = FloveCardVariant.Rose, onClick = onEdit) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s4),
        ) {
            Avatar(state.myName, size = AvatarSize.Lg, tone = AvatarTone.Me, image = state.myAvatar.toAvatarImage())
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s1)) {
                Text(
                    state.myName,
                    style = FloveTheme.type.heading,
                    color = FloveTheme.colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val couple = state.couple
                Text(
                    if (couple == null) {
                        stringResource(R.string.settings_not_paired)
                    } else {
                        stringResource(R.string.settings_paired_with, couple.partnerName)
                    },
                    style = FloveTheme.type.small,
                    color = FloveTheme.colors.text2,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            FloveButton(
                stringResource(R.string.settings_edit),
                onEdit,
                size = FloveButtonSize.Small,
                variant = FloveButtonVariant.Tonal,
            )
        }
    }
}

@Composable
private fun PremiumRow(
    active: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    FloveCard(modifier.fillMaxWidth(), accent = FloveTheme.colors.amber, onClick = onClick) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
        ) {
            Icon(FloveIcons.Crown, null, Modifier.size(FloveTheme.spacing.s6), tint = FloveTheme.colors.amber)
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(if (active) R.string.settings_premium_on else R.string.settings_premium_off),
                    style = FloveTheme.type.label,
                    color = FloveTheme.colors.text,
                )
                Text(
                    stringResource(
                        if (active) R.string.settings_premium_on_body else R.string.settings_premium_off_body,
                    ),
                    style = FloveTheme.type.small,
                    color = FloveTheme.colors.text2,
                )
            }
            Icon(FloveIcons.ChevronRight, null, Modifier.size(FloveTheme.spacing.s5), tint = FloveTheme.colors.text3)
        }
    }
}

/** A heading with its rows. */
@Composable
private fun Group(
    title: Int,
    modifier: Modifier,
    rows: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2)) {
        SectionHeader(stringResource(title))
        ListGroup(content = rows)
    }
}

@Composable
private fun CoupleGroup(
    couple: CoupleUi,
    onOpen: (NavKey) -> Unit,
    modifier: Modifier,
) {
    val date = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM) }
    Group(R.string.settings_group_us, modifier) {
        ListRow(
            title = stringResource(R.string.settings_together),
            icon = FloveIcons.Heart,
            tint = FloveTheme.colors.rose,
            value = couple.togetherSince?.format(date) ?: stringResource(R.string.settings_not_set),
            onClick = { onOpen(CoupleSettingsKey) },
        )
        ListRow(
            title = stringResource(R.string.settings_day_start),
            icon = FloveIcons.Clock,
            tint = FloveTheme.colors.violet2,
            subtitle = stringResource(R.string.settings_day_start_hint),
            value = formatMinutes(couple.dayStart) + "\n" + SettingsLogic.city(couple.zone),
            onClick = { onOpen(CoupleSettingsKey) },
        )
        ListRow(
            title = stringResource(R.string.hidden_title),
            icon = FloveIcons.CalendarHeart,
            tint = ActivityType.Calendar.color,
            divider = false,
            onClick = { onOpen(HiddenEventsKey) },
        )
    }
}

@Composable
private fun AppGroup(
    state: SettingsUiState,
    actions: SettingsActions,
    modifier: Modifier,
) {
    Group(R.string.settings_group_app, modifier) {
        ListRow(
            title = stringResource(R.string.notif_settings_title),
            icon = FloveIcons.Bell,
            tint = FloveTheme.colors.amber,
            subtitle = stringResource(R.string.settings_notifications_hint),
            onClick = { actions.onOpen(NotificationSettingsKey) },
        )
        ListRow(
            title = stringResource(R.string.settings_widgets),
            icon = FloveIcons.LayoutGrid,
            tint = FloveTheme.colors.rose,
            subtitle = stringResource(R.string.settings_widgets_hint),
            onClick = { actions.onOpen(WidgetsKey) },
        )
        ListRow(
            title = stringResource(R.string.settings_music),
            icon = FloveIcons.Music,
            tint = ActivityType.Music.color,
            subtitle = stringResource(R.string.settings_music_hint),
            onClick = { actions.onOpen(MusicSettingsKey) },
        )
        ListRow(
            title = stringResource(R.string.settings_language),
            icon = FloveIcons.Languages,
            tint = FloveTheme.colors.sky,
            subtitle = stringResource(R.string.settings_language_hint),
            divider = false,
        )
        SegmentedControl(
            options =
                listOf(
                    stringResource(R.string.settings_language_system),
                    stringResource(R.string.settings_language_english),
                    stringResource(R.string.settings_language_german),
                ),
            selectedIndex = state.language.ordinal,
            onSelect = { actions.onLanguage(AppLanguage.entries[it]) },
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = FloveTheme.spacing.s4)
                    .padding(top = FloveTheme.spacing.s1, bottom = FloveTheme.spacing.s4),
        )
    }
}

@Composable
private fun AccountGroup(
    partnerName: String?,
    onOpen: (NavKey) -> Unit,
    modifier: Modifier,
    onSignOut: () -> Unit,
) {
    Group(R.string.settings_group_account, modifier) {
        ListRow(
            title = stringResource(R.string.export_title),
            icon = FloveIcons.Download,
            tint = FloveTheme.colors.sky,
            onClick = { onOpen(ExportKey) },
        )
        ListRow(
            title = stringResource(R.string.settings_sign_out),
            icon = FloveIcons.LogOut,
            onClick = onSignOut,
            trailing = {},
        )
        if (partnerName != null) {
            ListRow(
                title = stringResource(R.string.settings_unpair, partnerName),
                icon = FloveIcons.UserMinus,
                danger = true,
                onClick = { onOpen(UnpairKey) },
            )
        }
        ListRow(
            title = stringResource(R.string.delete_title),
            icon = FloveIcons.Trash2,
            danger = true,
            divider = false,
            onClick = { onOpen(DeleteAccountKey) },
        )
    }
}

@Composable
private fun AboutGroup(
    developer: Boolean,
    actions: SettingsActions,
    modifier: Modifier,
) {
    Group(R.string.settings_group_about, modifier) {
        ListRow(
            title = stringResource(R.string.legal_title),
            icon = FloveIcons.ShieldCheck,
            tint = FloveTheme.colors.mint,
            onClick = { actions.onOpen(LegalKey) },
        )
        ListRow(
            title = stringResource(R.string.licences_title),
            icon = FloveIcons.FileText,
            divider = developer,
            onClick = { actions.onOpen(LicencesKey) },
        )
        if (developer) {
            ListRow(
                title = stringResource(R.string.settings_developer),
                icon = FloveIcons.Wrench,
                tint = FloveTheme.colors.peach,
                subtitle = stringResource(R.string.settings_developer_hint),
                divider = false,
                onClick = actions.onDeveloper,
            )
        }
    }
}

@Composable
internal fun ColumnScope.SignOutContent(
    busy: Boolean,
    onSignOut: () -> Unit,
    onCancel: () -> Unit,
) {
    val spacing = FloveTheme.spacing
    Text(
        stringResource(R.string.settings_sign_out_title),
        style = FloveTheme.type.title,
        color = FloveTheme.colors.text,
        textAlign = TextAlign.Center,
    )
    Text(
        stringResource(R.string.settings_sign_out_body),
        Modifier.padding(top = spacing.s2),
        style = FloveTheme.type.body,
        color = FloveTheme.colors.text2,
        textAlign = TextAlign.Center,
    )
    FloveButton(
        stringResource(R.string.settings_sign_out),
        onSignOut,
        Modifier.fillMaxWidth().padding(top = spacing.s5),
        loading = busy,
    )
    FloveButton(
        stringResource(R.string.settings_cancel),
        onCancel,
        Modifier.fillMaxWidth().padding(top = spacing.s2),
        variant = FloveButtonVariant.Ghost,
        enabled = !busy,
    )
}

private const val FIRST_GROUP = 3

private fun versionText(context: Context): String {
    val info = context.packageManager.getPackageInfo(context.packageName, 0)
    return "Flove ${info.versionName.orEmpty()} (${PackageInfoCompat.getLongVersionCode(info)})"
}
