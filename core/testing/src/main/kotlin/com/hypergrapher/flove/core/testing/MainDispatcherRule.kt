package com.hypergrapher.flove.core.testing

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.InternalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.CoroutineContext

/**
 * Runs `viewModelScope` on a test dispatcher, so delays use virtual time.
 *
 * After the test it ends everything that ran on Main and waits for it. Nobody clears the view models of a test, and
 * one that lives on calls Main from a database thread just when the next test replaces it: "Dispatchers.Main is used
 * concurrently with setting it", in whichever test happens to run then.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule(
    val dispatcher: TestDispatcher = UnconfinedTestDispatcher(),
) : TestWatcher() {
    private val main = RememberingDispatcher(dispatcher)

    override fun starting(description: Description) = Dispatchers.setMain(main)

    override fun finished(description: Description) {
        main.endAll()
        Dispatchers.resetMain()
    }
}

/** [inner], and the outermost jobs of all that ran on it. */
@OptIn(ExperimentalCoroutinesApi::class, InternalCoroutinesApi::class)
private class RememberingDispatcher(
    private val inner: TestDispatcher,
) : CoroutineDispatcher(),
    Delay by (inner as Delay) {
    private val roots: MutableSet<Job> = ConcurrentHashMap.newKeySet()

    override fun isDispatchNeeded(context: CoroutineContext): Boolean {
        remember(context)
        return inner.isDispatchNeeded(context)
    }

    override fun dispatch(
        context: CoroutineContext,
        block: Runnable,
    ) {
        remember(context)
        inner.dispatch(context, block)
    }

    private fun remember(context: CoroutineContext) {
        var job = context[Job] ?: return
        while (true) job = job.parent ?: break
        roots += job
    }

    fun endAll() {
        val end = System.nanoTime() + PATIENCE_NANOS
        while (true) {
            // work that was just ending may have started more
            roots.forEach { it.cancel() }
            inner.scheduler.runCurrent()
            if (roots.all { it.isCompleted }) return
            check(
                System.nanoTime() < end,
            ) { "Still running on Main after the test: ${roots.filterNot { it.isCompleted }}" }
            Thread.sleep(1)
        }
    }

    private companion object {
        const val PATIENCE_NANOS = 20_000_000_000L
    }
}
