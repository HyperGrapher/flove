package com.hypergrapher.flove.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import androidx.work.workDataOf
import com.hypergrapher.flove.core.data.WidgetPlacement
import com.hypergrapher.flove.core.data.WidgetUpdater
import com.hypergrapher.flove.core.model.widget.WidgetStyle
import com.hypergrapher.flove.core.testing.FeatureEnv
import com.hypergrapher.flove.core.testing.TEST_COUPLE
import com.hypergrapher.flove.widget.WidgetState.Companion.choose
import com.hypergrapher.flove.widget.WidgetState.Companion.show
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.IOException
import java.time.Duration

/** What happens around the widgets: the tapped heart, the kept style, the work that keeps them fresh. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class WidgetWorkTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun work() = WorkManagerTestInitHelper.initializeTestWorkManager(context, Configuration.Builder().build())

    private fun env(
        signedIn: Boolean = true,
        body: suspend TestScope.(FeatureEnv) -> Unit,
    ) = runTest(UnconfinedTestDispatcher()) {
        val env = FeatureEnv(context, backgroundScope, signedIn = signedIn)
        env.coupleSource.snapshot = TEST_COUPLE
        body(env)
    }

    private fun sender(env: FeatureEnv) = HeartSender(env.session, env.rituals, env.clock)

    @Test
    fun `a heart is sent once`() =
        env { env ->
            assertEquals(NudgeNote.Sent, sender(env).send())
            assertEquals(1, env.ritualsSource.nudges)
        }

    @Test
    fun `a refused heart says why`() =
        env { env ->
            val says =
                mapOf(
                    IllegalStateException("FLOVE:LIMIT_REACHED:nudge_pace") to NudgeNote.TooSoon,
                    IllegalStateException("FLOVE:LIMIT_REACHED:nudges") to NudgeNote.DailyLimit,
                    IOException() to NudgeNote.Failed,
                )
            says.forEach { (error, note) ->
                env.ritualsSource.failWith = error
                assertEquals(note, sender(env).send())
            }
        }

    @Test
    fun `signed out no heart is sent`() =
        env(signedIn = false) { env ->
            assertEquals(NudgeNote.Failed, sender(env).send())
            assertEquals(0, env.ritualsSource.nudges)
        }

    // review M18 L3
    @Test
    fun `two taps at once send one heart and the widget says it is on its way`() =
        env { env ->
            val prefs = mutablePreferencesOf()
            val onItsWay = CompletableDeferred<Unit>()
            val edit: suspend ((MutablePreferences) -> Unit) -> Unit = { change -> change(prefs) }
            // the first tap stops after "Sending" is written, the second arrives then
            val first = async { tapHeart(sender(env), edit, redraw = { onItsWay.await() }) }
            tapHeart(sender(env), edit, redraw = {})
            assertEquals(0, env.ritualsSource.nudges)
            assertEquals(NudgeNote.Sending, WidgetState.of(prefs).noteAt(env.clock.now()))
            onItsWay.complete(Unit)
            first.await()
            assertEquals(1, env.ritualsSource.nudges)
            assertEquals(NudgeNote.Sent, WidgetState.of(prefs).noteAt(env.clock.now()))
        }

    @Test
    fun `a note goes by itself and the style stays`() {
        val prefs = mutablePreferencesOf()
        assertEquals(WidgetStyle.Love, WidgetState.of(prefs).style)
        prefs.choose(WidgetStyle.Warm)
        prefs.show(NudgeNote.Sent, Boards.now)
        val state = WidgetState.of(prefs)
        assertEquals(NudgeNote.Sent, state.noteAt(Boards.now.plusSeconds(3)))
        assertNull(state.noteAt(Boards.now.plusSeconds(5)))
        assertEquals(WidgetStyle.Warm, state.style)
    }

    private fun refresher(
        env: FeatureEnv,
        scope: TestScope,
    ): WidgetRefresher {
        val source = WidgetSource(context, env.widgetData, env.clock)
        val placement = WidgetPlacement(env.preferences, emptySet())
        return WidgetRefresher(context, source, env.widgetData, placement, scope.backgroundScope)
    }

    private fun place(
        id: Int,
        receiver: Class<*>,
    ) = shadowOf(AppWidgetManager.getInstance(context))
        .addBoundWidget(id, AppWidgetProviderInfo().apply { provider = ComponentName(context, receiver) })

    // review M18 L6 and M1
    @Test
    fun `removing the last widget stops the jobs and clears the flag`() =
        env { env ->
            env.preferences.setWidgetsPlaced(true)
            WidgetWorker.keepFresh(context)
            WidgetWorker.at(context, Boards.now.plusSeconds(60), Boards.now)
            refresher(env, this).removed()
            val states = (scheduled(WidgetWorker.PERIODIC) + scheduled(WidgetWorker.TURN)).map { it.state }
            assertEquals(listOf(WorkInfo.State.CANCELLED, WorkInfo.State.CANCELLED), states)
            assertEquals(false, env.preferences.widgetsPlaced.value)
        }

    @Test
    fun `while another widget is placed the jobs and the flag stay`() =
        env { env ->
            env.preferences.setWidgetsPlaced(true)
            WidgetWorker.keepFresh(context)
            place(1, DaysWidgetReceiver::class.java)
            refresher(env, this).removed()
            assertEquals(WorkInfo.State.ENQUEUED, scheduled(WidgetWorker.PERIODIC).single().state)
            assertEquals(true, env.preferences.widgetsPlaced.value)
        }

    private fun worker(
        env: FeatureEnv,
        scope: TestScope,
        fetch: Boolean = true,
        drawing: WidgetUpdater? = null,
    ): WidgetWorker {
        val refresher = refresher(env, scope)
        val factory =
            object : WorkerFactory() {
                override fun createWorker(
                    appContext: Context,
                    workerClassName: String,
                    workerParameters: WorkerParameters,
                ): ListenableWorker =
                    WidgetWorker(appContext, workerParameters, env.widgetData, refresher, drawing ?: refresher)
            }
        return TestListenableWorkerBuilder<WidgetWorker>(context, workDataOf("fetch" to fetch))
            .setWorkerFactory(factory)
            .build()
    }

    private fun scheduled(name: String): List<WorkInfo> =
        WorkManager.getInstance(context).getWorkInfosForUniqueWork(name).get()

    // review M18 L5
    @Test
    fun `a fetch that failed is tried again, the one-time draw is not`() =
        env { env ->
            place(1, DaysWidgetReceiver::class.java)
            env.coupleSource.error = IOException()
            val drawn = mutableListOf<Boolean>()
            val drawing = WidgetUpdater { drawn += true }
            assertEquals(ListenableWorker.Result.retry(), worker(env, this, drawing = drawing).doWork())
            assertEquals(
                ListenableWorker.Result.success(),
                worker(env, this, fetch = false, drawing = drawing).doWork(),
            )
            assertEquals(2, drawn.size)
        }

    // review M18 L4
    @Test
    fun `a widget that cannot be drawn does not fail the job`() =
        env { env ->
            place(1, DaysWidgetReceiver::class.java)
            val broken = WidgetUpdater { error("launcher") }
            assertEquals(ListenableWorker.Result.success(), worker(env, this, drawing = broken).doWork())
        }

    @Test
    fun `every six hours with a network`() {
        WidgetWorker.keepFresh(context)
        val info = scheduled(WidgetWorker.PERIODIC).single()
        assertEquals(WorkInfo.State.ENQUEUED, info.state)
        assertEquals(Duration.ofHours(6).toMillis(), info.periodicityInfo?.repeatIntervalMillis)
        assertEquals(NetworkType.CONNECTED, info.constraints.requiredNetworkType)
    }

    @Test
    fun `the last widget gone ends the work`() =
        env { env ->
            WidgetWorker.keepFresh(context)
            WidgetWorker.at(context, Boards.now.plusSeconds(60), Boards.now)
            assertEquals(ListenableWorker.Result.success(), worker(env, this).doWork())
            val states = (scheduled(WidgetWorker.PERIODIC) + scheduled(WidgetWorker.TURN)).map { it.state }
            assertEquals(listOf(WorkInfo.State.CANCELLED, WorkInfo.State.CANCELLED), states)
        }

    @Test
    fun `the style page only accepts our own widgets`() {
        val widgets = shadowOf(AppWidgetManager.getInstance(context))

        fun place(
            id: Int,
            provider: ComponentName,
        ) = widgets.addBoundWidget(id, AppWidgetProviderInfo().apply { this.provider = provider })
        place(1, ComponentName(context, FeelingWidgetReceiver::class.java))
        place(2, ComponentName("com.example", FeelingWidgetReceiver::class.java.name))
        assertEquals(WidgetKind.Feeling, WidgetConfigActivity.kindOf(context, 1))
        assertNull(WidgetConfigActivity.kindOf(context, 2))
        assertNull(WidgetConfigActivity.kindOf(context, 3))
    }
}
