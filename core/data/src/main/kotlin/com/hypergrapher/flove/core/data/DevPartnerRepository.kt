package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.model.DevActionResult
import com.hypergrapher.flove.core.model.DevPartnerStatus
import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.model.memories.smallPhotoPath
import com.hypergrapher.flove.core.network.DevPartnerDataSource
import com.hypergrapher.flove.core.network.FloveServerException
import com.hypergrapher.flove.core.network.StorageDataSource
import com.hypergrapher.flove.core.network.runCatchingFlove
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

private const val ACTION_ADD_MEMORY = "add_memory"
private const val ACTION_ADD_MEMORY_PHOTO = "add_memory_photo"
private const val ACTION_HUM_DRAFT = "hum_draft"
private const val ACTION_HUM_SEND = "hum_send"

/**
 * The test partner bot (dev builds only, docs/plan/M04a-solo-testing.md). The server refuses everybody who is not
 * on the tester allowlist, so [status] doubles as "may this account see the Test partner screen".
 */
@Singleton
class DevPartnerRepository
    @Inject
    constructor(
        private val session: SessionRepository,
        private val couples: CoupleRepository,
        private val profiles: ProfileRepository,
        private val source: DevPartnerDataSource,
        private val storage: StorageDataSource,
        private val tune: DevTune,
    ) {
        /** Whether the signed-in account is a tester; false when signed out, offline or not allowed. */
        suspend fun isTester(): Boolean = session.state.value is SessionState.SignedIn && status() is Outcome.Success

        suspend fun status(): Outcome<DevPartnerStatus> = runCatchingFlove { source.status() }

        /** Creates the fake partner and pairs us; my couple and my partner's profile are fetched afterwards. */
        suspend fun create(): Outcome<Unit> = runCatchingFlove { source.create() }.alsoRefresh()

        /** Unpairs and deletes the fake partner; the app goes back to the pairing screen. */
        suspend fun remove(): Outcome<Unit> = runCatchingFlove { source.remove() }.alsoRefresh()

        suspend fun act(action: String): Outcome<DevActionResult> =
            runCatchingFlove { source.act(action) }.also { if (it is Outcome.Success) refreshAll() }

        suspend fun doEverything(): Outcome<List<DevActionResult>> =
            runCatchingFlove { source.doEverything() }.also { if (it is Outcome.Success) refreshAll() }

        /**
         * The bot adds a memory with one sample photo. The bot creates the memory (it is the creator, so it attaches
         * the photo); the phone uploads the photo into the memory's folder, as a couple member, before the bot attaches
         * it. A failed upload leaves the memory without its photo, and the result says so.
         */
        suspend fun addMemory(): Outcome<DevActionResult> =
            runCatchingFlove {
                val created = source.act(ACTION_ADD_MEMORY)
                val memoryId = created.memoryId ?: throw FloveServerException("INVALID:memory")
                val coupleId = couples.coupleId.first() ?: throw FloveServerException("NOT_PAIRED")
                val photo = DevSamplePhoto.encode()
                val path = "$coupleId/memories/$memoryId/${UUID.randomUUID()}.webp"
                storage.uploadMemoryPhoto(path, photo.bytes)
                storage.uploadMemoryPhoto(smallPhotoPath(path), photo.small)
                // The ids are UUIDs and the sizes are numbers, so the JSON needs no escaping.
                val args =
                    """{"memory_id":"$memoryId","path":"$path","width":${photo.width},"height":${photo.height}}"""
                source.act(ACTION_ADD_MEMORY_PHOTO, args)
                DevActionResult(ACTION_ADD_MEMORY, "ok", memoryId)
            }.also { if (it is Outcome.Success) refreshAll() }

        /** The bot hums: this phone makes the tune and uploads it for the bot, between its draft and sending it. */
        suspend fun hum(): Outcome<DevActionResult> =
            runCatchingFlove {
                val made = withContext(Dispatchers.Default) { tune.make() }
                val draft =
                    source.act(ACTION_HUM_DRAFT, """{"duration_ms":${made.durationMs},"peaks":${made.peaks}}""")
                val roundId = draft.roundId ?: throw FloveServerException("INVALID:round")
                storage.uploadHum(draft.path ?: throw FloveServerException("INVALID:round"), made.bytes)
                source.act(ACTION_HUM_SEND, """{"round_id":"$roundId"}""")
            }

        private suspend fun <T> Outcome<T>.alsoRefresh(): Outcome<T> {
            if (this is Outcome.Success) refreshAll()
            return this
        }

        private suspend fun refreshAll() {
            profiles.refreshMe()
            couples.refresh()
        }
    }
