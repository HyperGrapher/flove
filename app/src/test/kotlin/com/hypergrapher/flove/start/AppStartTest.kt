package com.hypergrapher.flove.start

import com.hypergrapher.flove.core.model.Couple
import com.hypergrapher.flove.core.model.CoupleSnapshot
import com.hypergrapher.flove.core.model.PremiumSource
import com.hypergrapher.flove.core.model.Profile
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
        assertEquals(AppStartState.Loading, routeFor(configured, SessionState.SignedIn("u1")))
    }

    @Test
    fun verifiedRecoveryCodeStaysOnTheAuthFlowUntilTheNewPasswordIsSet() {
        assertEquals(
            AppStartState.SignedOut,
            routeFor(configured, SessionState.SignedIn("u1"), passwordResetInProgress = true),
        )
        assertEquals(
            AppStartState.Loading,
            routeFor(configured, SessionState.SignedIn("u1"), passwordResetInProgress = false),
        )
    }

    private val me = Profile("u1", "Ada", onboardingStep = 1)
    private val couple =
        CoupleSnapshot(Couple("c1", "Europe/Berlin", 0, null, true, PremiumSource.None, null), partnerId = "u2")
    private val signedIn = SessionState.SignedIn("u1")

    private fun route(info: SignedInInfo) = routeFor(configured, signedIn, info = info)

    @Test
    fun withoutAProfileWeWaitForTheServerThenGiveUp() {
        assertEquals(AppStartState.Loading, route(SignedInInfo()))
        assertEquals(AppStartState.LoadFailed, route(SignedInInfo(refreshDone = true)))
    }

    @Test
    fun unfinishedSetUpGoesToOnboardingWhateverTheCouple() {
        assertEquals(AppStartState.Onboarding, route(SignedInInfo(me)))
        assertEquals(AppStartState.Onboarding, route(SignedInInfo(me.copy(onboardingStep = 3), refreshDone = true)))
    }

    @Test
    fun beingPairedEndsOnboardingAndGoesToMain() {
        assertEquals(AppStartState.Main, route(SignedInInfo(me, couple)))
        assertEquals(AppStartState.Main, route(SignedInInfo(me.copy(onboardingStep = 4), couple)))
    }

    @Test
    fun finishedSetUpWithoutAPartnerGoesToPairingOnlyOnceTheServerSaidSo() {
        val done = me.copy(onboardingStep = 4)
        assertEquals(AppStartState.Loading, route(SignedInInfo(done)))
        assertEquals(AppStartState.LoadFailed, route(SignedInInfo(done, refreshDone = true, coupleRefreshed = false)))
        assertEquals(AppStartState.Pairing, route(SignedInInfo(done, refreshDone = true, coupleRefreshed = true)))
    }

    // Review C1: going to the background never changes the route.
    @Test
    fun loadingNeverTakesTheFiveTabsAway() {
        assertEquals(AppStartState.Main, keepMain(AppStartState.Main, AppStartState.Loading))
        assertEquals(AppStartState.SignedOut, keepMain(AppStartState.Main, AppStartState.SignedOut))
        assertEquals(AppStartState.Pairing, keepMain(AppStartState.Main, AppStartState.Pairing))
        assertEquals(AppStartState.Loading, keepMain(AppStartState.SignedOut, AppStartState.Loading))
        assertEquals(AppStartState.Main, keepMain(AppStartState.Loading, AppStartState.Main))
    }
}
