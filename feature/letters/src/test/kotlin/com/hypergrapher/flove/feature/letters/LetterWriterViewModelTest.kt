package com.hypergrapher.flove.feature.letters

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.model.music.ChosenSong
import com.hypergrapher.flove.core.model.music.SongPick
import com.hypergrapher.flove.core.network.FloveServerException
import com.hypergrapher.flove.core.testing.FeatureEnv
import com.hypergrapher.flove.core.testing.MainDispatcherRule
import com.hypergrapher.flove.core.testing.TEST_COUPLE
import com.hypergrapher.flove.core.testing.testSong
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.time.Duration.Companion.seconds

/** Review M12 2026-12-21: the Writer's seal, errors, retry, saved state, Back and deleting a draft. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@OptIn(ExperimentalCoroutinesApi::class)
class LetterWriterViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val context: Context = ApplicationProvider.getApplicationContext()

    private suspend fun TestScope.paired(): FeatureEnv {
        val env = FeatureEnv(context, backgroundScope)
        env.coupleSource.snapshot = TEST_COUPLE
        env.couples.refresh()
        return env
    }

    private suspend fun writer(
        env: FeatureEnv,
        handle: SavedStateHandle = SavedStateHandle(),
        letterId: String? = null,
    ): LetterWriterViewModel {
        val vm =
            LetterWriterViewModel(
                "anytime",
                letterId,
                handle,
                env.letters,
                env.premium,
                env.profiles,
                env.signedUrls,
                env.songs,
                env.clock,
            )
        vm.state.first { !it.loading || it.loadFailed }
        return vm
    }

    private fun LetterWriterViewModel.type(
        title: String = "A title",
        body: String = "A few words",
    ) {
        onTitle(title)
        onBody(body)
    }

    @Test
    fun m2TwoQuickTapsOnSealConfirmSealOnce() =
        runTest(main.dispatcher, timeout = 30.seconds) {
            val env = paired()
            val vm = writer(env)
            try {
                vm.type()
                vm.onSealConfirm()
                vm.onSealConfirm()
                vm.state.first { it.sealed }
                assertEquals(1, env.lettersSource.sealCalls)
                assertEquals(1, env.lettersSource.createCalls)
            } finally {
                vm.viewModelScope.cancel()
            }
        }

    @Test
    fun h2AFailedSealShowsWhatWentWrong() =
        runTest(main.dispatcher, timeout = 30.seconds) {
            val env = paired()
            val vm = writer(env)
            try {
                vm.type()
                env.lettersSource.sealError = FloveServerException("INVALID:open_at")
                vm.onSealConfirm()
                assertEquals(WriterError.Date, vm.state.first { it.error != null }.error)
                assertFalse("the button is free again", vm.state.value.sealing)

                env.lettersSource.sealError = FloveServerException("PREMIUM_REQUIRED")
                vm.onSealConfirm()
                assertEquals(WriterError.Premium, vm.state.first { it.error == WriterError.Premium }.error)

                env.lettersSource.sealError = IllegalStateException("offline")
                vm.onSealConfirm()
                assertEquals(WriterError.Seal, vm.state.first { it.error == WriterError.Seal }.error)

                env.lettersSource.sealError = FloveServerException("LIMIT_REACHED:sealed_letters")
                vm.onSealConfirm()
                val limit = vm.state.first { it.limitReached }
                assertNull("the limit has its own sheet, not an error line", limit.error)
            } finally {
                vm.viewModelScope.cancel()
            }
        }

    @Test
    fun h3ASealThatFailsAndIsTriedAgainReusesTheDraft() =
        runTest(main.dispatcher, timeout = 30.seconds) {
            val env = paired()
            val vm = writer(env)
            try {
                vm.type()
                env.lettersSource.sealError = FloveServerException("LIMIT_REACHED:sealed_letters")
                vm.onSealConfirm()
                val failed = vm.state.first { it.limitReached }
                assertEquals("the draft id is kept", "letter-1", failed.letterId)

                env.lettersSource.sealError = null
                vm.onLimitDismiss()
                vm.onSealConfirm()
                vm.state.first { it.sealed }

                assertEquals("create_letter_draft once", 1, env.lettersSource.createCalls)
                assertEquals(2, env.lettersSource.sealCalls)
                assertEquals(1, env.lettersSource.letters.size)
            } finally {
                vm.viewModelScope.cancel()
            }
        }

    @Test
    fun m3WhatWasTypedComesBackWhenTheAppWasStopped() =
        runTest(main.dispatcher, timeout = 30.seconds) {
            val env = paired()
            val handle = SavedStateHandle()
            val first = writer(env, handle)
            try {
                first.type("Open when you miss me", "I am right here.")
                first.onDate(java.time.LocalDate.of(2027, 1, 5))
            } finally {
                first.viewModelScope.cancel()
            }

            val second = writer(env, handle)
            try {
                val state = second.state.value
                assertEquals("Open when you miss me", state.title)
                assertEquals("I am right here.", state.body)
                assertEquals(java.time.LocalDate.of(2027, 1, 5), state.date)
            } finally {
                second.viewModelScope.cancel()
            }
        }

    @Test
    fun m3WhatWasTypedInADraftWinsOverTheServersText() =
        runTest(main.dispatcher, timeout = 30.seconds) {
            val env = paired()
            val id = env.lettersSource.createDraft("anytime", "Saved title", "Saved text", null)
            env.letters.refresh()
            val handle = SavedStateHandle()
            val first = writer(env, handle, id)
            try {
                assertEquals("Saved title", first.state.value.title)
                first.onTitle("Edited title")
            } finally {
                first.viewModelScope.cancel()
            }
            val second = writer(env, handle, id)
            try {
                assertEquals("Edited title", second.state.value.title)
                assertEquals("Saved text", second.state.value.body)
            } finally {
                second.viewModelScope.cancel()
            }
        }

    @Test
    fun m3BackWithTextAsksAndNothingTypedLeavesAtOnce() =
        runTest(main.dispatcher, timeout = 30.seconds) {
            val env = paired()
            val empty = writer(env)
            try {
                empty.onBackTap()
                empty.state.first { it.closed }
            } finally {
                empty.viewModelScope.cancel()
            }

            val typed = writer(env)
            try {
                typed.type()
                typed.onBackTap()
                val asked = typed.state.first { it.askKeep }
                assertFalse("the sheet asks first", asked.closed)
                typed.onDiscard()
                typed.state.first { it.closed }
                assertTrue("nothing was saved", env.lettersSource.letters.isEmpty())
            } finally {
                typed.viewModelScope.cancel()
            }
        }

    @Test
    fun m3SaveAsDraftKeepsTheLetterUnsealed() =
        runTest(main.dispatcher, timeout = 30.seconds) {
            val env = paired()
            val vm = writer(env)
            try {
                vm.type()
                vm.onBackTap()
                vm.onSaveDraft()
                vm.state.first { it.closed }
                val letter = env.lettersSource.letters.single()
                assertTrue(letter.isDraft)
                assertEquals(0, env.lettersSource.sealCalls)
            } finally {
                vm.viewModelScope.cancel()
            }
        }

    @Test
    fun m3ADraftWithoutATitleCannotBeSavedButCanBeDiscarded() =
        runTest(main.dispatcher, timeout = 30.seconds) {
            val env = paired()
            val vm = writer(env)
            try {
                vm.onBody("only a text")
                assertFalse(vm.state.first { it.body.isNotEmpty() }.canSaveDraft)
                vm.onSaveDraft()
                assertTrue(env.lettersSource.letters.isEmpty())
            } finally {
                vm.viewModelScope.cancel()
            }
        }

    @Test
    fun m8ADraftIsDeletedAfterTheConfirmation() =
        runTest(main.dispatcher, timeout = 30.seconds) {
            val env = paired()
            val id = env.lettersSource.createDraft("anytime", "Draft", "Text", null)
            env.letters.refresh()
            val vm = writer(env, letterId = id)
            try {
                vm.onDeleteTap()
                vm.state.first { it.askDelete }
                vm.onDeleteConfirm()
                vm.state.first { it.closed }
                assertTrue(env.lettersSource.letters.isEmpty())
            } finally {
                vm.viewModelScope.cancel()
            }
        }

    @Test
    fun l6ADraftThatCannotBeReadIsNotEditableUntilTryAgainWorks() =
        runTest(main.dispatcher, timeout = 30.seconds) {
            val env = paired()
            val id = env.lettersSource.createDraft("anytime", "Draft", "Text", null)
            env.letters.refresh()
            env.lettersSource.error = FloveServerException("NOT_FOUND")
            val vm = writer(env, letterId = id)
            try {
                assertTrue(vm.state.value.loadFailed)
                vm.onSealTap()
                assertFalse(
                    "it cannot be sealed over a text it never read",
                    vm.state.first { it.loadFailed }.confirming,
                )

                env.lettersSource.error = null
                vm.onRetryLoad()
                val ok = vm.state.first { !it.loading && !it.loadFailed }
                assertEquals("Text", ok.body)
            } finally {
                vm.viewModelScope.cancel()
            }
        }

    @Test
    fun l4EveryErrorHasItsMessage() {
        assertEquals(WriterError.Date, writerErrorOf(FloveError.Validation("open_at")))
        assertEquals(WriterError.Seal, writerErrorOf(FloveError.Validation("title")))
        assertEquals(WriterError.Premium, writerErrorOf(FloveError.PremiumRequired))
        assertEquals(WriterError.Seal, writerErrorOf(FloveError.Network))
        assertTrue(isSealedLimit(FloveError.LimitReached("sealed_letters")))
        assertFalse(isSealedLimit(FloveError.LimitReached("photos")))
    }

    @Test
    fun theSongIsSealedWithTheLetterAndOutlivesTheProcess() =
        runTest(main.dispatcher, timeout = 30.seconds) {
            val env = paired()
            val handle = SavedStateHandle()
            val first = writer(env, handle)
            val ferry = testSong("ferry", "Slow Ferry", "Mira Sol")
            first.type()
            first.onSong(ChosenSong(SongPick.New(ferry.ref), ferry.ref, "Slow Ferry", "Mira Sol"))
            first.viewModelScope.cancel()

            val vm = writer(env, handle)
            try {
                assertEquals(
                    "Slow Ferry",
                    vm.state.value.song
                        .shown { null }
                        ?.title,
                )
                vm.onSealConfirm()
                val id = vm.state.first { it.sealed }.letterId
                val body = checkNotNull(id?.let { env.lettersSource.body(it) })
                assertEquals("new-${ferry.ref.id}", body.songId)
            } finally {
                vm.viewModelScope.cancel()
            }
        }
}
