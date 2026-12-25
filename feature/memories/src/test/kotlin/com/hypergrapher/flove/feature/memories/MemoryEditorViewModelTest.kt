package com.hypergrapher.flove.feature.memories

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import com.hypergrapher.flove.core.model.Couple
import com.hypergrapher.flove.core.model.CoupleSnapshot
import com.hypergrapher.flove.core.model.PremiumSource
import com.hypergrapher.flove.core.model.location.GeoPoint
import com.hypergrapher.flove.core.model.music.ChosenSong
import com.hypergrapher.flove.core.model.music.SongPick
import com.hypergrapher.flove.core.testing.FakeDeviceLocation
import com.hypergrapher.flove.core.testing.FeatureEnv
import com.hypergrapher.flove.core.testing.MainDispatcherRule
import com.hypergrapher.flove.core.testing.testSong
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant
import java.time.LocalDate
import kotlin.time.Duration.Companion.seconds

/** Review M11 H2: the editor's "today" is the couple's day, not the phone's calendar. */
@RunWith(RobolectricTestRunner::class)
@OptIn(ExperimentalCoroutinesApi::class)
class MemoryEditorViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val device = FakeDeviceLocation()
    private val context: Context = ApplicationProvider.getApplicationContext()

    // Los Angeles, 21:00 on Dec 20: the couple's day is Dec 20 while the UTC calendar already says Dec 21.
    private val couple =
        CoupleSnapshot(
            Couple("couple1", "America/Los_Angeles", 0, null, true, PremiumSource.None, null),
            partnerId = "partner",
        )

    private suspend fun newEditor(
        env: FeatureEnv,
        handle: SavedStateHandle = SavedStateHandle(),
    ): MemoryEditorViewModel {
        env.clock.current = Instant.parse("2026-12-21T05:00:00Z")
        env.coupleSource.snapshot = couple
        env.couples.refresh()
        return MemoryEditorViewModel(
            handle,
            env.memories,
            env.uploads,
            env.profiles,
            env.couples,
            env.clock,
            device,
            env.songs,
            env.premium,
            env.signedUrls,
        ).also { it.open(null, null) }
    }

    /** The state once the couple's day is known (Room answers on its own threads, so this waits in real time). */
    private suspend fun settled(vm: MemoryEditorViewModel): MemoryEditorState =
        vm.state.first { it.today == LocalDate.of(2026, 12, 20) }

    @Test
    fun aNewMemoryStartsOnTheCouplesDayAndThePickerStopsThere() =
        runTest(main.dispatcher, timeout = 30.seconds) {
            val env = FeatureEnv(context, backgroundScope)
            val vm = newEditor(env)
            try {
                val state = settled(vm)

                assertEquals(LocalDate.of(2026, 12, 20), state.date)
                assertEquals(LocalDate.of(2026, 12, 20), state.today)
            } finally {
                vm.viewModelScope.cancel()
            }
        }

    @Test
    fun anUntouchedDateIsLeftToTheServer() =
        runTest(main.dispatcher, timeout = 30.seconds) {
            val env = FeatureEnv(context, backgroundScope)
            val vm = newEditor(env)
            try {
                settled(vm)
                vm.setTitle("Late walk")

                vm.save()
                vm.state.first { env.memoriesSource.createdOn.isNotEmpty() }

                assertNull("the server's own today decides", env.memoriesSource.createdOn.single())
            } finally {
                vm.viewModelScope.cancel()
            }
        }

    @Test
    fun aDayThePersonPickedIsSent() =
        runTest(main.dispatcher, timeout = 30.seconds) {
            val env = FeatureEnv(context, backgroundScope)
            val vm = newEditor(env)
            try {
                settled(vm)
                vm.setTitle("Last week")
                vm.setDate(LocalDate.of(2026, 12, 13))

                vm.save()
                vm.state.first { env.memoriesSource.createdOn.isNotEmpty() }

                assertEquals(LocalDate.of(2026, 12, 13), env.memoriesSource.createdOn.single())
            } finally {
                vm.viewModelScope.cancel()
            }
        }

    @Test
    fun c1WhatWasTypedSurvivesTheAppBeingStopped() =
        runTest(main.dispatcher, timeout = 30.seconds) {
            val env = FeatureEnv(context, backgroundScope)
            val handle = SavedStateHandle()
            val first = newEditor(env, handle)
            try {
                settled(first)
                first.setTitle("Late walk")
                first.setPlace("The pier")
                first.setSide("The wind was loud")
                first.setDate(LocalDate.of(2026, 12, 13))
            } finally {
                first.viewModelScope.cancel()
            }

            // the process was stopped: a new view model gets the same saved state
            val second = newEditor(env, handle)
            try {
                val state = second.state.first { it.title.isNotEmpty() }
                assertEquals("Late walk", state.title)
                assertEquals("The pier", state.place)
                assertEquals("The wind was loud", state.side)
                assertEquals(LocalDate.of(2026, 12, 13), state.date)
            } finally {
                second.viewModelScope.cancel()
            }
        }

    @Test
    fun c1APickedPhotoIsCopiedToAppStorageAndComesBackAfterARestart() =
        runTest(main.dispatcher, timeout = 30.seconds) {
            val env = FeatureEnv(context, backgroundScope)
            val handle = SavedStateHandle()
            val original =
                java.io
                    .File(
                        context.cacheDir,
                        "picked-original.jpg",
                    ).apply { writeBytes(byteArrayOf(1, 2, 3)) }
            val first = newEditor(env, handle)
            try {
                settled(first)
                first.addPicked(listOf(android.net.Uri.fromFile(original)))
                val copy =
                    first.state
                        .first { it.picked.isNotEmpty() }
                        .picked
                        .single()
                assertEquals(
                    "the copy, not the picker's address",
                    "memory-picks",
                    java.io
                        .File(copy.path!!)
                        .parentFile
                        ?.name,
                )
                original.delete() // the picker's access is gone
            } finally {
                first.viewModelScope.cancel()
            }

            val second = newEditor(env, handle)
            try {
                val picked = second.state.first { it.picked.isNotEmpty() }.picked
                assertEquals(1, picked.size)
                assertEquals(3, java.io.File(picked.single().path!!).length())
            } finally {
                second.viewModelScope.cancel()
            }
        }

    @Test
    fun aSpotNamesAnEmptyPlaceAndSurvivesTheAppBeingStopped() =
        runTest {
            val env = FeatureEnv(context, backgroundScope)
            val handle = SavedStateHandle()
            val spot = GeoPoint(52.49, 13.39)
            device.names = mapOf(spot to "Bergmannstraße 12")
            val first = newEditor(env, handle)
            first.setPosition(spot)
            assertEquals("Bergmannstraße 12", first.state.first { it.place.isNotEmpty() }.place)
            first.viewModelScope.cancel()

            val second = newEditor(env, handle)
            assertEquals(spot, settled(second).position)
            // a name somebody typed stays
            second.setPlace("Our bench")
            second.setPosition(GeoPoint(52.5, 13.4))
            assertEquals("Our bench", second.state.first { it.place == "Our bench" }.place)
            second.viewModelScope.cancel()
        }

    @Test
    fun theSongIsSavedWithTheMemoryAndOutlivesTheProcess() =
        runTest(main.dispatcher, timeout = 30.seconds) {
            val env = FeatureEnv(context, backgroundScope)
            val handle = SavedStateHandle()
            val first = newEditor(env, handle)
            val ferry = testSong("ferry", "Slow Ferry", "Mira Sol")
            first.setTitle("The pier")
            first.setSong(ChosenSong(SongPick.New(ferry.ref), ferry.ref, "Slow Ferry", "Mira Sol"))
            first.viewModelScope.cancel()

            val vm = newEditor(env, handle)
            try {
                assertEquals(
                    "Slow Ferry",
                    vm.state
                        .first { it.song.chosen != null }
                        .song
                        .shown { null }
                        ?.title,
                )
                vm.save()
                vm.saveResults.first()
                assertEquals(listOf(SongPick.New(ferry.ref)), env.memoriesSource.songPicks)
            } finally {
                vm.viewModelScope.cancel()
            }
        }
}
