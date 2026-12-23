package com.hypergrapher.flove.core.testing

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.Description
import org.junit.runners.model.Statement

class MainDispatcherRuleTest {
    /** What a view model that nobody clears does: its work keeps coming back to Main from other threads. */
    private fun leak(): Job {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        repeat(LEAKS) { scope.launch { while (true) withContext(Dispatchers.Default) {} } }
        return scope.coroutineContext[Job]!!
    }

    @Test
    fun whatATestLeavesRunningIsOverBeforeMainIsReplaced() =
        repeat(ROUNDS) {
            lateinit var left: Job
            val test =
                object : Statement() {
                    override fun evaluate() {
                        left = leak()
                    }
                }
            // without the clean-up this throws "Dispatchers.Main is used concurrently with setting it"
            MainDispatcherRule().apply(test, Description.EMPTY).evaluate()
            assertTrue(left.isCompleted)
        }

    private companion object {
        const val ROUNDS = 100
        const val LEAKS = 4
    }
}
