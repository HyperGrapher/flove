package com.hypergrapher.flove.core.testing

import android.net.Uri
import com.hypergrapher.flove.core.data.AvatarPhotos
import com.hypergrapher.flove.core.data.AvatarPrepareResult
import java.io.File

/** Pretends every picked photo is fine, or unreadable when [unreadable] is set. */
class FakeAvatarPhotos : AvatarPhotos {
    val picked = mutableListOf<Uri>()
    var unreadable = false

    override suspend fun prepareAndQueue(uri: Uri): AvatarPrepareResult {
        picked += uri
        return if (unreadable) {
            AvatarPrepareResult.Unreadable
        } else {
            AvatarPrepareResult.Queued(
                File("avatar-${picked.size}.webp"),
            )
        }
    }
}
