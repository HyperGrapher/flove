package com.hypergrapher.flove.widget

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FloveTopBar
import com.hypergrapher.flove.core.designsystem.ListGroup
import com.hypergrapher.flove.core.designsystem.ListRow
import com.hypergrapher.flove.core.designsystem.cardIn
import com.hypergrapher.flove.core.designsystem.isScrolledPastTopBarThreshold
import com.hypergrapher.flove.core.designsystem.widgets.WidgetStage
import com.hypergrapher.flove.core.model.nav.WidgetsKey
import com.hypergrapher.flove.core.model.widget.WidgetBoard
import com.hypergrapher.flove.core.model.widget.WidgetStyle
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** A widget on the home screen. */
data class PlacedWidget(
    val id: Int,
    val style: WidgetStyle,
)

data class WidgetsUiState(
    val board: WidgetBoard.Together,
    val placed: Map<WidgetKind, List<PlacedWidget>> = emptyMap(),
    /** The launcher can be asked to add one; otherwise the page says how it is done by hand. */
    val canAdd: Boolean = false,
)

@HiltViewModel
class WidgetsViewModel
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        source: WidgetSource,
    ) : ViewModel() {
        private val placed = MutableStateFlow<Map<WidgetKind, List<PlacedWidget>>>(emptyMap())

        val state: StateFlow<WidgetsUiState?> =
            combine(source.moments, placed) { moment, widgets ->
                WidgetsUiState(
                    WidgetSource.preview(ContextCompat.getContextForLanguage(context), moment),
                    widgets,
                    canAdd(),
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MILLIS), null)

        private fun canAdd() =
            android.appwidget.AppWidgetManager
                .getInstance(context)
                ?.isRequestPinAppWidgetSupported == true

        /** Looks again at what is on the home screen: it changes only while this page is not in front. */
        fun look() {
            viewModelScope.launch {
                placed.value =
                    WidgetKind.entries.associateWith { kind ->
                        WidgetRefresher.placed(context, kind).map { PlacedWidget(it, WidgetStyles.of(context, it)) }
                    }
            }
        }

        fun add(kind: WidgetKind) {
            viewModelScope.launch {
                GlanceAppWidgetManager(context).requestPinGlanceAppWidget(kind.receiver, previewSize = kind.preview)
            }
        }

        private companion object {
            const val STOP_MILLIS = 5_000L
        }
    }

fun EntryProviderScope<NavKey>.widgetsEntry(onBack: () -> Unit) {
    entry<WidgetsKey> { WidgetsScreen(onBack) }
}

@Composable
private fun WidgetsScreen(
    onBack: () -> Unit,
    viewModel: WidgetsViewModel =
        androidx.hilt.navigation.compose
            .hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LifecycleResumeEffect(viewModel) {
        viewModel.look()
        onPauseOrDispose { }
    }
    WidgetsContent(state, onBack, viewModel::add) { context.startActivity(WidgetConfigActivity.intent(context, it)) }
}

/** The page without its view model: each widget on a wallpaper, with what can be done with it. */
@Composable
fun WidgetsContent(
    state: WidgetsUiState?,
    onBack: () -> Unit,
    onAdd: (WidgetKind) -> Unit,
    onStyle: (Int) -> Unit,
) {
    val spacing = FloveTheme.spacing
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize().background(FloveTheme.colors.bg)) {
        FloveTopBar(
            stringResource(R.string.widget_page_title),
            onBack = onBack,
            scrolled = scroll.isScrolledPastTopBarThreshold(),
        )
        if (state == null) return
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(scroll)
                .padding(horizontal = spacing.screen)
                .navigationBarsPadding()
                .padding(bottom = spacing.s8),
            verticalArrangement = Arrangement.spacedBy(spacing.s8),
        ) {
            Text(
                stringResource(R.string.widget_page_intro),
                style = FloveTheme.type.body,
                color = FloveTheme.colors.text2,
            )
            if (!state.canAdd) {
                Text(
                    stringResource(R.string.widget_page_add_hint),
                    style = FloveTheme.type.label,
                    color = FloveTheme.colors.text,
                )
            }
            WidgetKind.entries.forEachIndexed { i, kind ->
                KindSection(kind, state, Modifier.cardIn(i), { onAdd(kind) }, onStyle)
            }
        }
    }
}

@Composable
private fun KindSection(
    kind: WidgetKind,
    state: WidgetsUiState,
    modifier: Modifier,
    onAdd: () -> Unit,
    onStyle: (Int) -> Unit,
) {
    val spacing = FloveTheme.spacing
    val placed = state.placed[kind].orEmpty()
    val style = (placed.firstOrNull()?.style ?: WidgetStyle.Love).shownWith(state.board.premium)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(spacing.s3)) {
        WidgetStage { KindPreview(kind, state.board, style, Modifier.padding(spacing.s5)) }
        Column {
            Text(stringResource(kind.title), style = FloveTheme.type.section, color = FloveTheme.colors.text)
            Text(stringResource(kind.text), style = FloveTheme.type.small, color = FloveTheme.colors.text2)
        }
        if (placed.isNotEmpty()) {
            ListGroup {
                placed.forEachIndexed { i, widget ->
                    ListRow(
                        title = stringResource(R.string.widget_page_change),
                        icon = FloveIcons.Palette,
                        tint = FloveTheme.colors.rose,
                        value = stringResource(widget.style.shownWith(state.board.premium).title),
                        divider = i < placed.lastIndex,
                        onClick = { onStyle(widget.id) },
                    )
                }
            }
        }
        if (state.canAdd) {
            FloveButton(
                stringResource(R.string.widget_page_add),
                onAdd,
                variant = if (placed.isEmpty()) FloveButtonVariant.Tonal else FloveButtonVariant.Ghost,
                size = FloveButtonSize.Small,
                leadingIcon = FloveIcons.Plus,
            )
        }
    }
}
