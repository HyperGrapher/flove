package com.hypergrapher.flove.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.model.widget.WidgetStyle
import com.hypergrapher.flove.widget.WidgetState.Companion.choose
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Picks the style of one widget. Android 8 to 11 opens it when a widget is added (leaving it again adds none), Android
 * 12 and later from the widget's own menu, and the Widgets page in Settings on every version.
 */
@AndroidEntryPoint
class WidgetConfigActivity : AppCompatActivity() {
    @Inject lateinit var source: WidgetSource

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        setResult(Activity.RESULT_CANCELED, result)
        val kind = kindOf(this, id)
        if (kind == null) {
            finish()
            return
        }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        val boards = source.moments.map { WidgetSource.preview(this, it) }
        setContent {
            FloveTheme {
                val board by boards.collectAsStateWithLifecycle(null)
                val style by produceState<WidgetStyle?>(null) { value = WidgetStyles.of(this@WidgetConfigActivity, id) }
                val now = board
                val chosen = style
                if (now == null || chosen == null) {
                    Box(Modifier.fillMaxSize().background(FloveTheme.colors.bg))
                } else {
                    StylePicker(
                        kind = kind,
                        board = now,
                        initial = chosen,
                        onUse = { use(kind, id, it, result) },
                        onPremium = { startActivity(openIntent(this, "flove://open/premium")) },
                        onClose = ::finish,
                    )
                }
            }
        }
    }

    private fun use(
        kind: WidgetKind,
        id: Int,
        style: WidgetStyle,
        result: Intent,
    ) {
        lifecycleScope.launch {
            WidgetStyles.set(this@WidgetConfigActivity, kind, id, style)
            setResult(Activity.RESULT_OK, result)
            finish()
        }
    }

    companion object {
        /** The kind of the widget with this id, or null when it is not one of ours: other apps can start this too. */
        fun kindOf(
            context: Context,
            id: Int,
        ): WidgetKind? {
            val provider = AppWidgetManager.getInstance(context)?.getAppWidgetInfo(id)?.provider ?: return null
            if (provider.packageName != context.packageName) return null
            return WidgetKind.entries.firstOrNull { it.receiver.name == provider.className }
        }

        fun intent(
            context: Context,
            id: Int,
        ): Intent = Intent(context, WidgetConfigActivity::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
    }
}

/** The stored style of a placed widget. */
internal object WidgetStyles {
    suspend fun of(
        context: Context,
        id: Int,
    ): WidgetStyle {
        val glanceId = GlanceAppWidgetManager(context).getGlanceIdBy(id)
        return WidgetState.of(getAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId)).style
    }

    suspend fun set(
        context: Context,
        kind: WidgetKind,
        id: Int,
        style: WidgetStyle,
    ) {
        val glanceId = GlanceAppWidgetManager(context).getGlanceIdBy(id)
        updateAppWidgetState(context, glanceId) { it.choose(style) }
        kind.widget().update(context, glanceId)
    }
}
