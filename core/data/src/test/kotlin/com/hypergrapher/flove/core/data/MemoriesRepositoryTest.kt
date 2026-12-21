package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/** M11: the couple's memories as Room holds them (docs/design/02-backend.md 4.7). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@OptIn(ExperimentalCoroutinesApi::class)
class MemoriesRepositoryTest {
    @Test
    fun refreshStoresTheServersListWithPhotosAndSides() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            val id = env.memoriesSource.create("Lake day", LocalDate.of(2026, 7, 4), "Lake", "The boat")
            env.memoriesSource.addPhoto(id, "couple1/memories/$id/a.webp", 2048, 1536)
            env.memories.refresh()

            val list = env.memories.memories.first()
            assertEquals(listOf("Lake day"), list.map { it.title })
            assertEquals(1, list.single().photos.size)
            assertEquals(
                ME.id,
                list
                    .single()
                    .sides
                    .single()
                    .userId,
            )
            assertEquals(
                "The boat",
                list
                    .single()
                    .sides
                    .single()
                    .body,
            )
        }

    @Test
    fun aNewerListReplacesTheOldOne() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            env.memoriesSource.create("First", null, null, null)
            env.memories.refresh()
            env.memoriesSource.memories.clear()
            env.memoriesSource.create("Second", null, null, null)
            env.memories.refresh()

            assertEquals(
                listOf("Second"),
                env.memories.memories
                    .first()
                    .map { it.title },
            )
        }

    @Test
    fun deletingRemovesTheMemoryAndItsPhotoFiles() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            val id = (env.memories.create("Gone", null, null, null) as Outcome.Success).value
            env.memoriesSource.addPhoto(id, "couple1/memories/$id/a.webp", 10, 10)
            env.memories.refresh()

            assertTrue(env.memories.delete(id) is Outcome.Success)
            assertEquals(
                listOf("couple1/memories/$id/a.webp", "couple1/memories/$id/a_s.webp"),
                env.storageSource.deleted,
            )
            assertTrue(
                env.memories.memories
                    .first()
                    .isEmpty(),
            )
        }

    @Test
    fun removingAPhotoDeletesItsFile() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            val id = (env.memories.create("Photos", null, null, null) as Outcome.Success).value
            val photo = (env.memories.addPhoto(id, "couple1/memories/$id/b.webp", 10, 10) as Outcome.Success).value

            assertTrue(env.memories.removePhoto(photo) is Outcome.Success)
            assertEquals(
                listOf("couple1/memories/$id/b.webp", "couple1/memories/$id/b_s.webp"),
                env.storageSource.deleted,
            )
            assertTrue(
                env.memories.memories
                    .first()
                    .single()
                    .photos
                    .isEmpty(),
            )
        }

    @Test
    fun feedInfoHasTitlesAndTheMemoriesIWroteASideOf() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            val mine = (env.memories.create("Mine", null, null, "my side") as Outcome.Success).value
            env.memories.create("Theirs only", null, null, null)
            env.memories.refresh()

            val info = env.memories.observeFeedInfo(ME.id).first()
            assertEquals(2, info.ids.size)
            assertEquals(setOf(mine), info.mySideIds)
            assertEquals("Mine", info.titles[mine])
        }

    @Test
    fun signedOutRefreshIsUnauthorized() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope, signedIn = false)

            assertEquals(Outcome.Failure(FloveError.Unauthorized), env.memories.refresh())
        }

    @Test
    fun aMemoryEventRefreshesTheList() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            env.memoriesSource.create("From the partner", null, null, null)

            MemorySyncAction(env.memories).refresh("couple1")

            assertEquals(
                listOf("From the partner"),
                env.memories.memories
                    .first()
                    .map { it.title },
            )
        }

    // M4: a burst of sync events costs one fetch plus at most one more, never one per event.
    @Test
    fun fiveRefreshesAtOnceCostAtMostTwoFetches() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            env.memoriesSource.listDelayMs = 500
            env.memoriesSource.create("One", null, null, null)

            val jobs = List(5) { async { env.memories.refresh() } }
            jobs.awaitAll()

            assertTrue("fetches: ${env.memoriesSource.listCalls}", env.memoriesSource.listCalls <= 2)
            assertEquals(
                1,
                env.memories.memories
                    .first()
                    .size,
            )
        }

    // M2: asking for the partner's side goes to the server; its refusals reach the caller as errors.
    @Test
    fun askingForASideCallsTheServerAndPassesItsRefusal() =
        runTest(UnconfinedTestDispatcher()) {
            val env = DataTestEnv(backgroundScope)
            val id = (env.memories.create("Lake day", null, null, null) as Outcome.Success).value

            assertTrue(env.memories.askForSide(id) is Outcome.Success)
            assertEquals(listOf(id), env.memoriesSource.asked)

            env.memoriesSource.error =
                com.hypergrapher.flove.core.network
                    .FloveServerException("CONFLICT")
            assertTrue(env.memories.askForSide(id) is Outcome.Failure)
        }
}
