package com.hypergrapher.flove.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.RemoteViews
import androidx.annotation.LayoutRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.datastore.preferences.core.Preferences
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.ContentScale
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import com.hypergrapher.flove.core.designsystem.widgets.HeartState
import com.hypergrapher.flove.core.designsystem.widgets.WidgetFace
import com.hypergrapher.flove.core.designsystem.widgets.WidgetPictures
import com.hypergrapher.flove.core.designsystem.widgets.WidgetSpec
import com.hypergrapher.flove.core.model.widget.WidgetBoard
import com.hypergrapher.flove.core.model.widget.WidgetRules
import com.hypergrapher.flove.core.model.widget.WidgetStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/**
 * One of the four widgets (M18). The face is drawn as two pictures by [WidgetPictures] (a launcher has neither our font
 * nor gradients), with the heart button and the one-shot animations as views of their own on top. The size is the exact
 * one the launcher gives, so nothing is stretched and the text fits what is there.
 */
abstract class FloveWidget(
    val kind: WidgetKind,
) : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(
        context: Context,
        id: GlanceId,
    ) {
        val deps = widgetDeps(context)
        val source = deps.source()
        val photos = deps.photos()
        val first = source.moments.first()
        provideContent {
            LiveWidget(context, kind, source, first) { board, show -> photos.load(board, show) }
        }
    }

    override suspend fun providePreview(
        context: Context,
        widgetCategory: Int,
    ) {
        val language = ContextCompat.getContextForLanguage(context)
        val board = widgetDeps(context).source().previewBoard(language)
        provideContent { WidgetLayer(language, kind, board, WidgetStyle.Love, FacePhotos(), null, kind.preview) }
    }
}

/**
 * A widget while its session runs: everything it shows follows the newest [WidgetMoment], the language and zone too
 * (review M18 M5).
 */
@Composable
internal fun LiveWidget(
    context: Context,
    kind: WidgetKind,
    source: WidgetSource,
    first: WidgetMoment,
    loadPhotos: suspend (WidgetBoard, (FacePhotos) -> Unit) -> Unit,
) {
    val moment by source.moments.collectAsState(first)
    val language = remember(moment.language) { ContextCompat.getContextForLanguage(context) }
    val board = remember(moment) { WidgetRules.board(moment.facts, moment.now) }
    val pictures by produceState(FacePhotos(), board) { loadPhotos(board) { value = it } }
    val state = WidgetState.of(currentState<Preferences>())
    val note = state.noteAt(moment.now)
    // the note goes by itself: this composition is still running a few seconds after the tap
    LaunchedEffect(state.noteUntil) {
        val left = state.noteUntil - moment.now.toEpochMilli()
        if (state.note != null && left > 0) {
            delay(left)
            source.touch()
        }
    }
    val format = WidgetFormat(moment.language, moment.zone, moment.twentyFourHour)
    WidgetLayer(language, kind, board, state.style, pictures, note, format = format)
}

class DaysWidget : FloveWidget(WidgetKind.Days)

class CountdownWidget : FloveWidget(WidgetKind.Countdown)

class FeelingWidget : FloveWidget(WidgetKind.Feeling)

class QuestionsWidget : FloveWidget(WidgetKind.Questions)

abstract class FloveWidgetReceiver(
    private val kind: WidgetKind,
) : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = kind.widget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetWorker.keepFresh(context)
        widgetDeps(context).refresher().added()
    }

    /** The last widget of this kind is gone (review M18 L6); the other kinds may still be there. */
    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        widgetDeps(context).refresher().removed()
    }
}

class DaysWidgetReceiver : FloveWidgetReceiver(WidgetKind.Days)

class CountdownWidgetReceiver : FloveWidgetReceiver(WidgetKind.Countdown)

class FeelingWidgetReceiver : FloveWidgetReceiver(WidgetKind.Feeling)

class QuestionsWidgetReceiver : FloveWidgetReceiver(WidgetKind.Questions)

/** Everything a widget shows, for one board. [preview] is its size where the launcher gives none. */
@Composable
internal fun WidgetLayer(
    context: Context,
    kind: WidgetKind,
    board: WidgetBoard,
    chosen: WidgetStyle,
    photos: FacePhotos,
    note: NudgeNote?,
    preview: DpSize? = null,
    format: WidgetFormat = WidgetFormat.of(context),
) {
    val style = chosen.shownWith((board as? WidgetBoard.Together)?.premium == true)
    // keyed on the format too: from Android 13 the context stays the same object when the language changes
    val words = remember(context, format) { WidgetFaces(context, format.zone, format.twentyFourHour) }
    val face = remember(words, board, photos, note) { words.face(kind, board, photos, note) }
    val pictures = remember(context) { WidgetPictures(context) }
    val size = preview ?: LocalSize.current.takeIf { it.width > 0.dp && it.height > 0.dp } ?: kind.preview
    val open = actionStartActivity(openIntent(context, kind.link(board)))
    // a screen reader hears what is on the widget and what a tap does (review M18 L7)
    val opens = context.getString(R.string.widget_open_spoken, face.spoken.trimEnd('.'))
    var surface =
        GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .semantics { contentDescription = opens }
            .clickable(open)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        surface = surface.cornerRadius(android.R.dimen.system_app_widget_background_radius)
    }
    Box(surface) {
        val back = remember(style, face, size) { pictures.backdrop(style, face, size, cornerOf(context)) }
        val content = remember(style, face, size) { pictures.content(style, face, size, cornerOf(context)) }
        Image(ImageProvider(back), null, GlanceModifier.fillMaxSize(), ContentScale.FillBounds)
        Image(ImageProvider(content), null, GlanceModifier.fillMaxSize(), ContentScale.Fit)
        Extras(context, face, style, size, pictures, words.heartAction(board))
    }
}

/** The parts on top of the pictures: what can be tapped on its own, and what moves. */
@Composable
private fun Extras(
    context: Context,
    face: WidgetFace,
    style: WidgetStyle,
    size: DpSize,
    pictures: WidgetPictures,
    heartAction: String,
) {
    when (face) {
        is WidgetFace.Days -> {
            val (end, top) = WidgetSpec.badge(size.width)
            // the echo is larger than the badge and shares its centre
            val around = (WidgetSpec.ECHO - WidgetSpec.BADGE) / 2
            Corner(end - around, top - around) { Effect(context, R.layout.widget_fx_echo, WidgetSpec.ECHO) }
            Corner(end, top) { Picture(remember(style) { pictures.badge(style) }, WidgetSpec.BADGE) }
        }

        is WidgetFace.Countdown -> {
            Corner(0.dp, WidgetSpec.sparkles(size.height, face)) {
                Effect(context, R.layout.widget_fx_twinkle, WidgetSpec.SPARKLES)
            }
        }

        is WidgetFace.Feeling -> {
            if (face.received) {
                Box(GlanceModifier.fillMaxHeight(), Alignment.CenterStart) {
                    Box(GlanceModifier.padding(start = WidgetSpec.echoStart(size.height))) {
                        Effect(context, R.layout.widget_fx_echo, WidgetSpec.ECHO)
                    }
                }
            }
            HeartButton(context, face, style, size, pictures, heartAction)
        }

        is WidgetFace.Questions -> {
            Chevron(style, pictures)
        }

        is WidgetFace.Invite -> {
            if (WidgetSpec.wide(size.width.value, size.height.value)) Chevron(style, pictures)
        }
    }
}

@Composable
private fun HeartButton(
    context: Context,
    face: WidgetFace.Feeling,
    style: WidgetStyle,
    size: DpSize,
    pictures: WidgetPictures,
    label: String,
) {
    val heart = WidgetSpec.heart(size.height)
    val picture = remember(style, face.heart) { pictures.heartButton(style, face.heart) }
    val effect =
        when (face.heart) {
            HeartState.Sending -> R.layout.widget_fx_send
            HeartState.Sent -> R.layout.widget_fx_burst
            HeartState.Ready, HeartState.Failed -> null
        }
    val send: Action = actionRunCallback<SendHeartAction>()
    Box(GlanceModifier.fillMaxSize(), Alignment.CenterEnd) {
        // the whole end of the widget is the button, so a thumb never opens the app by accident
        Box(GlanceModifier.width(heart + WidgetSpec.HEART_END * 2).fillMaxHeight(), Alignment.Center) {
            if (effect != null) Effect(context, effect, minOf(heart + WidgetSpec.HEART_END * 2, size.height))
            Box(GlanceModifier.fillMaxSize().clickable(send), Alignment.Center) {
                Image(ImageProvider(picture), label, GlanceModifier.size(heart))
            }
        }
    }
}

@Composable
private fun Chevron(
    style: WidgetStyle,
    pictures: WidgetPictures,
) {
    Box(GlanceModifier.fillMaxSize(), Alignment.CenterEnd) {
        Box(GlanceModifier.padding(end = WidgetSpec.CHEVRON_END)) {
            Picture(remember(style) { pictures.chevron(style) }, WidgetSpec.CHEVRON)
        }
    }
}

@Composable
private fun Corner(
    end: Dp,
    top: Dp,
    content: @Composable () -> Unit,
) = Box(GlanceModifier.fillMaxSize(), Alignment.TopEnd) {
    Box(GlanceModifier.padding(top = top.coerceAtLeast(0.dp), end = end.coerceAtLeast(0.dp))) { content() }
}

@Composable
private fun Picture(
    bitmap: android.graphics.Bitmap,
    side: Dp,
) = Image(ImageProvider(bitmap), null, GlanceModifier.size(side))

@Composable
private fun Effect(
    context: Context,
    @LayoutRes layout: Int,
    side: Dp,
) = AndroidRemoteViews(RemoteViews(context.packageName, layout), GlanceModifier.size(side))

/** The launcher's own corner on Android 12 and later, ours before that. */
private fun cornerOf(context: Context): Dp =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val pixels = context.resources.getDimension(android.R.dimen.system_app_widget_background_radius)
        (pixels / context.resources.displayMetrics.density).dp
    } else {
        WidgetSpec.CORNER
    }

/** Opens the app, on the screen [link] names. The same intent a notification uses. */
internal fun openIntent(
    context: Context,
    link: String?,
): Intent {
    val launch =
        context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?: Intent(Intent.ACTION_MAIN).setPackage(context.packageName)
    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    return if (link == null) launch else launch.setAction(Intent.ACTION_VIEW).setData(Uri.parse(link))
}
