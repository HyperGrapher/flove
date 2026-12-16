package com.hypergrapher.flove.start

import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.network.FloveBackendConfig
import org.junit.Assert.assertEquals
import org.junit.Test

class AppStartTest {
    private val configured = FloveBackendConfig("https://example.test", "sb_publishable_x")

    @Test
    fun missingKeysShowNotConfiguredWhateverTheSession() {
        val none = FloveBackendConfig("", "")
        assertEquals(
            AppStartState.NotConfigured(listOf("SUPABASE_URL", "SUPABASE_PUBLISHABLE_KEY")),
            routeFor(none, SessionState.SignedOut),
        )
        assertEquals(
            AppStartState.NotConfigured(listOf("SUPABASE_PUBLISHABLE_KEY")),
            routeFor(FloveBackendConfig("https://example.test", ""), SessionState.Unknown),
        )
    }

    @Test
    fun configuredFollowsTheSession() {
        assertEquals(AppStartState.Loading, routeFor(configured, SessionState.Unknown))
        assertEquals(AppStartState.SignedOut, routeFor(configured, SessionState.SignedOut))
        assertEquals(AppStartState.SignedIn("u1"), routeFor(configured, SessionState.SignedIn("u1")))
    }

    @Test
    fun verifiedRecoveryCodeStaysOnTheAuthFlowUntilTheNewPasswordIsSet() {
        assertEquals(
            AppStartState.SignedOut,
            routeFor(configured, SessionState.SignedIn("u1"), passwordResetInProgress = true),
        )
        assertEquals(
            AppStartState.SignedIn("u1"),
            routeFor(configured, SessionState.SignedIn("u1"), passwordResetInProgress = false),
        )
    }
}
