package com.hypergrapher.flove.feature.memories

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.designsystem.Avatar
import com.hypergrapher.flove.core.designsystem.AvatarPair
import com.hypergrapher.flove.core.designsystem.AvatarSize
import com.hypergrapher.flove.core.designsystem.AvatarTone
import com.hypergrapher.flove.core.designsystem.FloveBrushes
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FlovePill
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.PhotoImage
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.SceneArt
import com.hypergrapher.flove.core.designsystem.cardClick
import com.hypergrapher.flove.core.model.memories.Memory
import com.hypergrapher.flove.core.model.memories.MemoryPhoto
import com.hypergrapher.flove.core.model.memories.OnThisDayMemory
import com.hypergrapher.flove.core.model.memories.smallPhotoPath
import java.time.LocalDate
import java.util.Locale

/** The "On this day" card (mockup `11-memories.html` `.otd`), also on Home: the memory's cover under a dark scrim. */
@Composable
fun OnThisDayCard(
    memory: OnThisDayMemory,
    photoUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    val locale = LocalConfiguration.current.locales[0]
    Box(
        modifier
            .fillMaxWidth()
            .height(FloveTheme.sizes.onThisDayHeight)
            .cardClick(onClick)
            .clip(RoundedCornerShape(FloveTheme.radii.cardLarge))
            .background(FloveBrushes.night)
            .border(1.dp, c.violetLine, RoundedCornerShape(FloveTheme.radii.cardLarge)),
    ) {
        if (memory.coverPath == null) {
            SceneArt(
                Scene.Photos,
                Modifier.align(Alignment.CenterEnd).padding(end = FloveTheme.spacing.s4),
                size = FloveTheme.sizes.sceneEmpty,
            )
        }
        memory.coverPath?.let { path ->
            // The card takes the small version (the VM signs `smallPhotoPath(coverPath)`).
            PhotoImage(
                model = photoUrl,
                cacheKey = photoCacheKey(smallPhotoPath(path), full = false),
                modifier = Modifier.matchParentSize(),
            )
        }
        Box(Modifier.matchParentSize().background(FloveBrushes.photoScrim))
        FlovePill(
            text = pluralStringResource(R.plurals.memories_on_this_day, memory.yearsAgo, memory.yearsAgo),
            modifier = Modifier.padding(FloveTheme.spacing.s4),
            icon = FloveIcons.History,
        )
        Column(Modifier.align(Alignment.BottomStart).padding(FloveTheme.spacing.s5)) {
            Text(
                memory.title,
                style = FloveTheme.type.heading,
                color = c.onAccent,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (memory.placeName != null) Text(
                dateAndPlace(memory.placeName, memory.happenedOn, locale),
                style = FloveTheme.type.small,
                color = c.onAccent.copy(alpha = 0.82f),
            )
        }
    }
}

/** "Belgrad Forest · Dec 16, 2025", or just the date when the memory has no place. */
internal fun dateAndPlace(
    place: String?,
    day: LocalDate,
    locale: Locale,
): String {
    val date = MemoryFormat.full(day, locale)
    return if (place.isNullOrBlank()) date else "$place · $date"
}

/** Coil's cache key of a photo: the storage path and the size, so a thumbnail never stands in for the full photo. */
internal fun photoCacheKey(
    path: String,
    full: Boolean,
): String = if (full) "$path#l" else "$path#s"

/** The cover of a memory: its photo, or the night gradient with a picture mark while it has none. */
@Composable
internal fun CoverPhoto(
    photo: MemoryPhoto?,
    urls: Map<String, String>,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    shape: Shape = RectangleShape,
    full: Boolean = false,
) {
    if (photo == null) {
        Box(modifier.clip(shape).background(FloveBrushes.night), contentAlignment = Alignment.Center) {
            Icon(
                FloveIcons.Images,
                contentDescription = null,
                tint = FloveTheme.colors.text3,
                modifier = Modifier.size(FloveTheme.spacing.s8),
            )
        }
    } else {
        // Covers in lists and grids load the small version; only the detail's big cover loads the full one (M5).
        val path = if (full) photo.path else photo.smallPath
        PhotoImage(
            model = urls[path],
            cacheKey = photoCacheKey(path, full),
            modifier = modifier,
            contentDescription = contentDescription,
            shape = shape,
        )
    }
}

/**
 * Whose sides a memory has, as one line: both avatars when both are written, otherwise the partner's avatar with a rose
 * "Add yours" when mine is missing (the gentle nudge of mockup `11-memories.html`).
 */
@Composable
internal fun SideStatus(
    memory: Memory,
    state: MemoriesUiState,
) {
    val c = FloveTheme.colors
    val myWrote = state.myId?.let { memory.sideOf(it) } != null
    val partnerWrote = state.partnerId?.let { memory.sideOf(it) } != null
    val myInitial = state.myName.take(1)
    val partnerInitial = state.partnerName.take(1)
    Row(verticalAlignment = Alignment.CenterVertically) {
        when {
            myWrote && partnerWrote -> {
                AvatarPair(myInitial, partnerInitial, size = AvatarSize.Xs)
                Text(
                    stringResource(R.string.memories_side_both),
                    style = FloveTheme.type.caption,
                    color = c.text3,
                    modifier = Modifier.padding(start = FloveTheme.spacing.s2),
                )
            }

            partnerWrote -> {
                Avatar(partnerInitial, size = AvatarSize.Xs, tone = AvatarTone.Partner)
                Text(
                    stringResource(R.string.memories_side_partner_wrote, state.partnerName),
                    style = FloveTheme.type.caption,
                    color = c.text3,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = FloveTheme.spacing.s2),
                )
                Text(
                    " · " + stringResource(R.string.memories_side_add_yours),
                    style = FloveTheme.type.caption.copy(fontWeight = FontWeight.Bold),
                    color = c.roseText,
                    maxLines = 1,
                )
            }

            myWrote -> {
                Avatar(myInitial, size = AvatarSize.Xs, tone = AvatarTone.Me)
                Text(
                    stringResource(R.string.memories_side_waiting, state.partnerName),
                    style = FloveTheme.type.caption,
                    color = c.text3,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = FloveTheme.spacing.s2),
                )
            }

            else -> {
                Text(stringResource(R.string.memories_side_none), style = FloveTheme.type.caption, color = c.text3)
            }
        }
    }
}

/** A photo count with its plural, e.g. "6 photos". */
@Composable
internal fun photoCount(count: Int): String = pluralStringResource(R.plurals.memories_photo_count, count, count)
