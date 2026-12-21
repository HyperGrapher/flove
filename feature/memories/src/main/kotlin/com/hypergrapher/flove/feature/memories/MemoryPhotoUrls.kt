package com.hypergrapher.flove.feature.memories

import com.hypergrapher.flove.core.data.SignedUrls
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * The signed URLs of memory photos that one screen shows, by storage path. [SignedUrls] caches them for the whole app;
 * this only keeps the ones this screen has asked for, so the screen recomposes when one arrives.
 */
internal class MemoryPhotoUrls(
    private val signed: SignedUrls,
) {
    private val resolved = MutableStateFlow<Map<String, String>>(emptyMap())
    val urls: StateFlow<Map<String, String>> = resolved.asStateFlow()

    /** Fetches the URLs of the [paths] not known yet. A photo that cannot be signed (offline) stays without one. */
    suspend fun ensure(paths: Collection<String>) {
        paths.distinct().filter { it !in resolved.value }.forEach { path ->
            val url = signed.memoryPhoto(path) ?: return@forEach
            resolved.update { it + (path to url) }
        }
    }
}
