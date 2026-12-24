package com.hypergrapher.flove.core.model.music

/**
 * What a shared text points at, by the same rules as `readLink` on the server (docs/design/14-music.md 4.4). Both are
 * tested with `supabase/functions/_shared/testdata/song_links.json`.
 */
sealed interface SongLink {
    data class Found(
        val ref: SongRef,
    ) : SongLink

    /** `spotify.link/{code}` hides the song's id; only the server can follow it. */
    data class Short(
        val code: String,
    ) : SongLink

    companion object {
        private val ADDRESS = Regex("""https://[^\s<>"']+""", RegexOption.IGNORE_CASE)
        private val PARTS = Regex("""^https://([^/?#]+)([^?#]*)(?:\?([^#]*))?""", RegexOption.IGNORE_CASE)
        private val TRAILING = Regex("""[).,!?;:\]]+$""")
        private val TRACK_PATH = Regex("""(?:/intl-[a-z-]+)?/track/([^/]+)""")
        private val SHORT_PATH = Regex("""/([A-Za-z0-9]+)""")
        private val YOUTUBE_HOSTS = setOf("music.youtube.com", "www.youtube.com", "youtube.com", "m.youtube.com")

        /** The first https address of [text] as a song; null when it is something else. */
        fun read(text: String): SongLink? {
            val address = ADDRESS.find(text)?.value?.replace(TRAILING, "") ?: return null
            val (host, rawPath, query) = PARTS.find(address)?.destructured ?: return null
            val path = rawPath.removeSuffix("/")
            return when (val name = host.lowercase()) {
                "open.spotify.com" -> {
                    TRACK_PATH.matchEntire(path)?.let { found(SongService.Spotify, it.groupValues[1]) }
                }

                "spotify.link" -> {
                    SHORT_PATH.matchEntire(path)?.let { Short(it.groupValues[1]) }
                }

                "youtu.be" -> {
                    found(SongService.YouTube, path.removePrefix("/"))
                }

                else -> {
                    query
                        .takeIf { name in YOUTUBE_HOSTS && path == "/watch" }
                        ?.split('&')
                        ?.firstOrNull { it.startsWith("v=") }
                        ?.let { found(SongService.YouTube, it.removePrefix("v=")) }
                }
            }
        }

        private fun found(
            service: SongService,
            id: String,
        ): Found? = SongRef(service, id).takeIf { it.valid }?.let(::Found)
    }
}
