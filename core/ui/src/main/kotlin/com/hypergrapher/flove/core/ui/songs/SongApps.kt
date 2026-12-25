package com.hypergrapher.flove.core.ui.songs

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import com.hypergrapher.flove.core.model.music.SongRef
import com.hypergrapher.flove.core.model.music.SongService

/**
 * The app of a music service, empty for a hum. Both names stand in the app's `<queries>`, or Android 11 and later hide
 * them.
 */
val SongService.packageName: String
    get() =
        when (this) {
            SongService.Spotify -> "com.spotify.music"
            SongService.YouTube -> "com.google.android.apps.youtube.music"
            SongService.Hum -> ""
        }

private val SongService.site: String
    get() =
        when (this) {
            SongService.Spotify -> "https://open.spotify.com"
            SongService.YouTube -> "https://music.youtube.com"
            SongService.Hum -> ""
        }

object SongApps {
    fun installed(
        context: Context,
        service: SongService,
    ): Boolean =
        try {
            context.packageManager.getPackageInfo(service.packageName, 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }

    /** The song in its own app, else in the browser. False when this phone can open neither. */
    fun open(
        context: Context,
        song: SongRef,
    ): Boolean {
        val page = view(song.url)
        return start(context, view(song.url).setPackage(song.service.packageName)) || start(context, page)
    }

    /** The music app itself, else its site. */
    fun launch(
        context: Context,
        service: SongService,
    ): Boolean {
        val app = context.packageManager.getLaunchIntentForPackage(service.packageName)
        return (app != null && start(context, app)) || start(context, view(service.site))
    }

    /** The app's page in the Play Store, else on the web. */
    fun install(
        context: Context,
        service: SongService,
    ): Boolean =
        start(context, view("market://details?id=${service.packageName}")) ||
            start(context, view("https://play.google.com/store/apps/details?id=${service.packageName}"))

    private fun view(address: String) = Intent(Intent.ACTION_VIEW, Uri.parse(address))

    private fun start(
        context: Context,
        intent: Intent,
    ): Boolean =
        try {
            // the music app gets its own task, so Back leads through it and not into it from Flove
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
}
