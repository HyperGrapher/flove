package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.common.getOrNull
import com.hypergrapher.flove.core.model.memories.fullPhotoPath
import com.hypergrapher.flove.core.network.StorageDataSource
import com.hypergrapher.flove.core.network.runCatchingFlove
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/** Signed URLs last an hour on the server; ask again a little before that. */
private val URL_REUSE = Duration.ofMinutes(50)

/**
 * Avatars are private, so they load from signed URLs (docs/design/01-architecture.md §7). The URL is cached per
 * storage path until shortly before it expires; the image cache itself is keyed by the path, not the URL.
 */
@Singleton
class SignedUrls
    @Inject
    constructor(
        private val storage: StorageDataSource,
        private val clock: Clock,
    ) : SignOutHook {
        private data class Entry(
            val url: String,
            val validUntil: Instant,
        )

        private val mutex = Mutex()
        private val cache = HashMap<String, Entry>()

        /** A signed URL for the avatar at [path], or null when it cannot be fetched (offline, no access). */
        suspend fun avatar(path: String): String? = signed(path) { storage.signedAvatarUrl(it) }

        /**
         * A signed URL for a memory photo at [path] (`couple-media`), or null when it cannot be fetched. A photo that
         * has no small version (uploaded before small files existed, or by the Test partner's older actions) is
         * answered with its full photo, so lists and thumbnails are never empty (review M11, phone test).
         */
        suspend fun memoryPhoto(path: String): String? =
            signed(path) { storage.signedMemoryPhotoUrl(it) }
                ?: fullPhotoPath(path)?.let { full -> signed(full) { storage.signedMemoryPhotoUrl(it) } }

        /** A signed URL for a letter's photo in `couple-media`, or null when it cannot be fetched (M12). */
        suspend fun letterPhoto(path: String): String? = signed(path) { storage.signedLetterPhotoUrl(it) }

        /** A signed URL for a hum in `couple-audio`, or null when it cannot be fetched (M21D). */
        suspend fun hum(path: String): String? = signed(path) { storage.signedHumUrl(it) }

        private suspend fun signed(
            path: String,
            fetch: suspend (String) -> String,
        ): String? =
            mutex.withLock {
                val now = clock.now()
                cache[path]?.takeIf { it.validUntil.isAfter(now) }?.let { return it.url }
                val url = runCatchingFlove { fetch(path) }.getOrNull()
                if (url != null) cache[path] = Entry(url, now.plus(URL_REUSE))
                url
            }

        /** Both the path and a signed URL, for the avatar widgets; null without a path or while offline. */
        suspend fun link(path: String?): com.hypergrapher.flove.core.model.AvatarLink? =
            path?.let { p ->
                avatar(p)?.let {
                    com.hypergrapher.flove.core.model
                        .AvatarLink(p, it)
                }
            }

        fun clear() {
            cache.clear()
        }

        /** Signed URLs are per account: another user must not get them from this cache (review L12). */
        override suspend fun onUserGone() = mutex.withLock { cache.clear() }
    }
