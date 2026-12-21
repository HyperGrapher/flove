package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.model.letters.LetterOccasion
import com.hypergrapher.flove.core.network.FloveServerException
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import javax.inject.Singleton

/** Review M12 2026-12-21: the seal that is tried again, a removed photo, deleted drafts and the sync actions. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LettersReviewTest {
    private val photo = "couple1/letters/old.webp"

    private suspend fun TestScope.env(): DataTestEnv {
        val env = DataTestEnv(backgroundScope)
        env.coupleSource.snapshot = COUPLE
        env.couples.refresh()
        return env
    }

    private fun draft(
        letterId: String? = null,
        photo: ByteArray? = null,
        kept: String? = null,
        original: String? = null,
    ) = LetterDraft(letterId, LetterOccasion.Anytime, "Title", "Body", null, photo, kept, original)

    /** A draft on the server that has a photo, the way an earlier session left it. */
    private suspend fun DataTestEnv.draftWithPhoto(): String {
        val id = lettersSource.createDraft("anytime", "Title", "Body", null)
        lettersSource.updateDraft(id, "Title", "Body", null, photo, false)
        lettersSource.updates.clear()
        return id
    }

    @Test
    fun h3ASealThatFailsAndIsTriedAgainKeepsTheSameDraftAndUploadsOnce() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            env.lettersSource.sealedLimit = 0 // every seal is refused: the limit
            val first = env.letters.seal(draft(photo = byteArrayOf(1, 2)))
            assertTrue(first.result is Outcome.Failure)
            assertEquals("letter-1", first.letterId)
            assertNotNull("the uploaded photo is remembered", first.photoPath)
            assertTrue("the text and the photo reached the draft", first.saved)

            val second =
                env.letters.seal(draft(letterId = first.letterId, kept = first.photoPath, original = first.photoPath))
            val third =
                env.letters.seal(
                    draft(letterId = second.letterId, kept = second.photoPath, original = second.photoPath),
                )

            assertEquals("create_letter_draft once", 1, env.lettersSource.createCalls)
            assertEquals("the photo is uploaded once", 1, env.storageSource.uploaded.size)
            assertEquals(first.letterId, third.letterId)
            assertEquals(first.photoPath, third.photoPath)
            assertEquals(3, env.lettersSource.sealCalls)
            env.close()
        }

    @Test
    fun h3ADraftThatCouldNotBeCreatedHasNoIdYet() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            env.lettersSource.error = FloveServerException("INVALID:title")
            val out = env.letters.seal(draft())
            assertNull(out.letterId)
            assertFalse(out.saved)
            assertEquals(Outcome.Failure(FloveError.Validation("title")), out.result)
            env.close()
        }

    @Test
    fun m1RemovingADraftsPhotoSendsTheClearFlagAndDeletesTheObject() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            val id = env.draftWithPhoto()
            val out = env.letters.save(draft(letterId = id, kept = null, original = photo))
            assertTrue(out.result is Outcome.Success)
            assertTrue(
                "the server is told to clear it",
                env.lettersSource.updates
                    .single()
                    .clearPhoto,
            )
            assertNull(
                env.lettersSource.bodies
                    .getValue(id)
                    .photoPath,
            )
            assertEquals("L11: the object goes", listOf(photo), env.storageSource.deleted)
            env.close()
        }

    @Test
    fun l11AReplacedPhotoIsDeletedAndTheNewOneIsKept() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            val id = env.draftWithPhoto()
            val out = env.letters.save(draft(letterId = id, photo = byteArrayOf(9), kept = null, original = photo))
            assertTrue(out.result is Outcome.Success)
            assertEquals(
                out.photoPath,
                env.lettersSource.bodies
                    .getValue(id)
                    .photoPath,
            )
            assertFalse(
                env.lettersSource.updates
                    .single()
                    .clearPhoto,
            )
            assertEquals(listOf(photo), env.storageSource.deleted)
            assertTrue(out.photoPath in env.storageSource.uploaded)
            env.close()
        }

    @Test
    fun aKeptPhotoIsNeitherClearedNorDeleted() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            val id = env.draftWithPhoto()
            env.letters.save(draft(letterId = id, kept = photo, original = photo))
            assertFalse(
                env.lettersSource.updates
                    .single()
                    .clearPhoto,
            )
            assertEquals(
                photo,
                env.lettersSource.bodies
                    .getValue(id)
                    .photoPath,
            )
            assertTrue(env.storageSource.deleted.isEmpty())
            env.close()
        }

    @Test
    fun m8ADraftIsDeletedWithItsPhotoButASealedLetterIsNot() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            val id = env.draftWithPhoto()
            assertTrue(env.letters.deleteDraft(id) is Outcome.Success)
            assertTrue(env.lettersSource.letters.none { it.id == id })
            assertEquals(listOf(photo), env.storageSource.deleted)

            val sealed = env.lettersSource.createDraft("anytime", "Sent", "Body", null)
            env.lettersSource.sealedLimit = null
            env.lettersSource.seal(sealed)
            assertEquals(Outcome.Failure(FloveError.Conflict), env.letters.deleteDraft(sealed))
            assertTrue(env.lettersSource.letters.any { it.id == sealed })
            env.close()
        }

    @Test
    fun l3ARejoinFetchesTheLetterListOnce() =
        runTest(UnconfinedTestDispatcher()) {
            val env = env()
            // the three letter events share one action, as the singleton does in the app
            val action = LetterSyncAction(env.letters)
            val actions = mapOf("letter_sealed" to action, "letter_delivered" to action, "letter_opened" to action)
            val dispatcher = SyncDispatcher(actions, env.couples, env.feed)
            val before = env.lettersSource.listCalls
            dispatcher.catchUp()
            assertEquals(1, env.lettersSource.listCalls - before)
            env.close()
        }

    @Test
    fun l3TheSyncActionsOfMultiEventModulesAreSingletons() {
        assertNotNull(LetterSyncAction::class.java.getAnnotation(Singleton::class.java))
        assertNotNull(MemorySyncAction::class.java.getAnnotation(Singleton::class.java))
    }
}
