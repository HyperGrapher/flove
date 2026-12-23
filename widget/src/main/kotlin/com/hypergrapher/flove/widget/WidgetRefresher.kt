package com.hypergrapher.flove.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.collection.intSetOf
import androidx.core.content.edit
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.updateAll
import com.hypergrapher.flove.core.common.FloveLog
import com.hypergrapher.flove.core.data.ApplicationScope
import com.hypergrapher.flove.core.data.WidgetDataRepository
import com.hypergrapher.flove.core.data.WidgetPlacement
import com.hypergrapher.flove.core.data.WidgetUpdater
import com.hypergrapher.flove.core.model.widget.WidgetRules
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.milliseconds

/** Draws the placed widgets again and knows when they next have to change by themselves. */
@Singleton
class WidgetRefresher
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val source: WidgetSource,
        private val repository: WidgetDataRepository,
        private val placement: WidgetPlacement,
        @param:ApplicationScope private val scope: CoroutineScope,
    ) : WidgetUpdater {
        private var watching: Job? = null

        override suspend fun update() {
            val placed = anyPlaced(context)
            placement.set(placed)
            if (!placed) return
            source.touch()
            WidgetKind.entries.forEach { it.widget().updateAll(context) }
            WidgetWorker.keepFresh(context)
            val moment = source.moments.first()
            WidgetWorker.at(context, WidgetRules.nextChange(moment.facts, moment.now), moment.now)
        }

        /** A first widget of a kind was placed; the system may not list it yet. */
        fun added() {
            scope.launch { guarded { placement.set(true) } }
        }

        /**
         * A kind of widget is gone. When it was the last one, the jobs stop and the silent pushes end (review M18 L6,
         * M1).
         */
        fun removed() {
            if (anyPlaced(context)) return
            WidgetWorker.stop(context)
            scope.launch { guarded { placement.set(false) } }
        }

        /**
         * While the app runs, whatever changes on the phone (an answer, a sign-out, realtime) reaches the widgets.
         * Called each time the main screen is created, which a new language does too.
         */
        @OptIn(FlowPreview::class)
        fun start() {
            // a session still running draws again with the new language, also when nothing else changed
            source.touch()
            scope.launch { guarded { update() } }
            if (watching?.isActive != true) {
                watching = scope.launch { repository.facts.debounce(SETTLE).collect { guarded { update() } } }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                scope.launch { guarded { publishPreviews() } }
            }
        }

        /** Android 15's widget picker shows what the app hands it. The system limits how often: once per version. */
        @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
        private suspend fun publishPreviews() {
            val store = context.getSharedPreferences(PREVIEWS, Context.MODE_PRIVATE)
            val installed = context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode
            val key = "$installed-${androidx.core.content.ContextCompat
                .getContextForLanguage(context)
                .resources.configuration.locales[0]}"
            if (store.getString(PREVIEWS, null) == key) return
            val manager = GlanceAppWidgetManager(context)
            val home = intSetOf(AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN)
            val done =
                WidgetKind.entries.all {
                    manager.setWidgetPreviews(it.receiver.kotlin, home) ==
                        GlanceAppWidgetManager.SET_WIDGET_PREVIEWS_RESULT_SUCCESS
                }
            if (done) store.edit { putString(PREVIEWS, key) }
        }

        @Suppress("TooGenericExceptionCaught") // a launcher that misbehaves must not take the app down
        private suspend fun guarded(block: suspend () -> Unit) {
            try {
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                FloveLog.w("widgets", "not drawn: ${error.javaClass.simpleName}")
            }
        }

        companion object {
            private val SETTLE = 400.milliseconds
            private const val PREVIEWS = "widget_previews"

            /** The ids of the placed widgets of one kind, asked from the system. */
            fun placed(
                context: Context,
                kind: WidgetKind,
            ): List<Int> =
                AppWidgetManager
                    .getInstance(context)
                    ?.getAppWidgetIds(ComponentName(context, kind.receiver))
                    ?.toList()
                    .orEmpty()

            fun anyPlaced(context: Context): Boolean = WidgetKind.entries.any { placed(context, it).isNotEmpty() }
        }
    }

@Module
@InstallIn(SingletonComponent::class)
abstract class WidgetModule {
    @Binds
    @IntoSet
    abstract fun updater(impl: WidgetRefresher): WidgetUpdater
}
