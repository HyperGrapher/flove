package com.hypergrapher.flove.feature.onboarding

import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.model.OnboardingSteps
import com.hypergrapher.flove.core.testing.FakeAvatarPhotos
import com.hypergrapher.flove.core.testing.FeatureEnv
import com.hypergrapher.flove.core.testing.MainDispatcherRule
import com.hypergrapher.flove.core.testing.TEST_ME
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate

class OnboardingRulesTest {
    @Test
    fun nameMustHaveOneToThirtyCharactersAfterTrimming() {
        assertEquals(NameProblem.Empty, OnboardingRules.validateName(""))
        assertEquals(NameProblem.Empty, OnboardingRules.validateName("   "))
        assertNull(OnboardingRules.validateName(" A "))
        assertNull(OnboardingRules.validateName("x".repeat(30)))
        assertEquals(NameProblem.TooLong, OnboardingRules.validateName("x".repeat(31)))
    }

    @Test
    fun daysTogetherCountsWholeDaysAndNeverGoesNegative() {
        val today = LocalDate.of(2026, 12, 16)
        assertEquals(412L, OnboardingRules.daysTogether(LocalDate.of(2025, 10, 30), today))
        assertEquals(0L, OnboardingRules.daysTogether(today, today))
        assertEquals(0L, OnboardingRules.daysTogether(today.plusDays(3), today))
        assertNull(OnboardingRules.daysTogether(null, today))
    }

    @Test
    fun resumeShowsTheSavedStepButNeverBeyondPairing() {
        assertEquals(OnboardingSteps.NAME, OnboardingRules.resumeStep(0))
        assertEquals(OnboardingSteps.START_DATE, OnboardingRules.resumeStep(2))
        assertEquals(OnboardingSteps.PAIR, OnboardingRules.resumeStep(3))
        assertEquals(OnboardingSteps.PAIR, OnboardingRules.resumeStep(4))
        assertEquals(OnboardingSteps.NAME, OnboardingRules.resumeStep(-1))
    }
}

private suspend fun OnboardingViewModel.settled() = state.first { !it.saving }

@RunWith(RobolectricTestRunner::class)
class OnboardingViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()

    private suspend fun TestScope.vm(
        saved: Int = 0,
        env: FeatureEnv = FeatureEnv(context, backgroundScope, TEST_ME.copy(onboardingStep = saved)),
        photos: FakeAvatarPhotos = FakeAvatarPhotos(),
    ): Triple<OnboardingViewModel, FeatureEnv, FakeAvatarPhotos> {
        env.profiles.refreshMe()
        val model = OnboardingViewModel(env.profiles, photos, env.signedUrls, env.clock)
        // Room answers on its own threads: wait until the view model has read the profile.
        model.state.first { it.loaded }
        return Triple(model, env, photos)
    }

    @Test
    fun startsAtTheSavedStepWithTheSavedName() =
        runTest(main.dispatcher) {
            val (vm, env) = vm(saved = 2)
            assertTrue(vm.state.value.loaded)
            assertEquals(OnboardingSteps.START_DATE, vm.state.value.step)
            assertEquals("Ada", vm.state.value.name)
            env.close()
        }

    @Test
    fun anEmptyNameStaysOnTheStepWithAProblem() =
        runTest(main.dispatcher) {
            val (vm, env) = vm()
            vm.onNameChange("  ")
            vm.onContinue()
            vm.settled()
            assertEquals(NameProblem.Empty, vm.state.value.nameProblem)
            assertEquals(OnboardingSteps.NAME, vm.state.value.step)
            assertTrue("nothing was sent", env.profileSource.stepCalls.isEmpty())
            vm.onNameChange("Ada B")
            assertNull(vm.state.value.nameProblem)
            env.close()
        }

    @Test
    fun nameInputIsCutAtThirtyCharacters() =
        runTest(main.dispatcher) {
            val (vm, env) = vm()
            vm.onNameChange("x".repeat(45))
            assertEquals(30, vm.state.value.name.length)
            env.close()
        }

    @Test
    fun continueSavesTheTrimmedNameAndTheStepThenMovesOn() =
        runTest(main.dispatcher) {
            val (vm, env) = vm()
            vm.onNameChange("  Ada B  ")
            vm.onContinue()
            vm.settled()
            assertEquals("Ada B", env.profileSource.profiles["me"]?.displayName)
            assertEquals(listOf(OnboardingSteps.PHOTO), env.profileSource.stepCalls)
            assertEquals(OnboardingSteps.PHOTO, vm.state.value.step)
            assertFalse(vm.state.value.saving)
            env.close()
        }

    @Test
    fun aFailedSaveKeepsTheStepAndShowsTheError() =
        runTest(main.dispatcher) {
            val (vm, env) = vm()
            env.profileSource.error = java.io.IOException("offline")
            vm.onContinue()
            vm.settled()
            assertEquals(OnboardingSteps.NAME, vm.state.value.step)
            assertEquals(FloveError.Network, vm.state.value.error)
            assertFalse(vm.state.value.saving)

            env.profileSource.error = null
            vm.onContinue()
            vm.settled()
            assertNull(vm.state.value.error)
            assertEquals(OnboardingSteps.PHOTO, vm.state.value.step)
            env.close()
        }

    @Test
    fun backOnlyChangesWhatIsShown() =
        runTest(main.dispatcher) {
            val (vm, env) = vm(saved = 2)
            vm.onBack()
            assertEquals(OnboardingSteps.PHOTO, vm.state.value.step)
            assertEquals(
                2,
                env.profiles
                    .observeMe()
                    .first()
                    ?.onboardingStep,
            )
            vm.onBack()
            vm.onBack()
            assertEquals("never before the first step", OnboardingSteps.NAME, vm.state.value.step)
            env.close()
        }

    @Test
    fun pickingAPhotoQueuesItsUploadAndShowsItAtOnce() =
        runTest(main.dispatcher) {
            val (vm, env, photos) = vm(saved = 1)
            vm.onPhotoPicked(Uri.parse("content://media/1"))
            yield()
            assertEquals(1, photos.picked.size)
            assertNotNull(vm.state.value.pickedPhoto)
            assertFalse(vm.state.value.photoUnreadable)
            vm.onPhotoPicked(null)
            assertEquals("cancelling the picker changes nothing", 1, photos.picked.size)
            env.close()
        }

    @Test
    fun anUnreadablePhotoShowsAMessageAndKeepsTheOldOne() =
        runTest(main.dispatcher) {
            val (vm, env, photos) = vm(saved = 1)
            photos.unreadable = true
            vm.onPhotoPicked(Uri.parse("content://media/2"))
            yield()
            assertTrue(vm.state.value.photoUnreadable)
            assertNull(vm.state.value.pickedPhoto)
            env.close()
        }

    @Test
    fun theStartDateIsSavedAndSkippingClearsIt() =
        runTest(main.dispatcher) {
            val (vm, env) = vm(saved = 2)
            val day = LocalDate.of(2025, 10, 30)
            vm.onDateChosen(day)
            vm.onContinue()
            vm.settled()
            assertEquals(day, env.profileSource.profiles["me"]?.togetherSince)
            assertEquals(OnboardingSteps.PAIR, vm.state.value.step)
            env.close()
        }

    @Test
    fun skippingTheDateSavesNothingButStillMovesOn() =
        runTest(main.dispatcher) {
            val (vm, env) = vm(saved = 2)
            vm.onDateChosen(LocalDate.of(2025, 1, 1))
            vm.onSkipDate()
            vm.settled()
            assertNull(env.profileSource.profiles["me"]?.togetherSince)
            assertEquals(OnboardingSteps.PAIR, vm.state.value.step)
            env.close()
        }

    @Test
    fun daysTogetherFollowsTheChosenDate() =
        runTest(main.dispatcher) {
            val (vm, env) = vm(saved = 2)
            assertNull(vm.state.value.daysTogether)
            vm.onDateChosen(
                vm.state.value.today
                    .minusDays(412),
            )
            assertEquals(412L, vm.state.value.daysTogether)
            env.close()
        }
}
