package com.hypergrapher.flove.feature.memories

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.designsystem.Avatar
import com.hypergrapher.flove.core.designsystem.AvatarSize
import com.hypergrapher.flove.core.designsystem.AvatarTone
import com.hypergrapher.flove.core.designsystem.CardEdge
import com.hypergrapher.flove.core.designsystem.FloveBottomSheet
import com.hypergrapher.flove.core.designsystem.FloveBrushes
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveCardVariant
import com.hypergrapher.flove.core.designsystem.FloveIconButton
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FlovePill
import com.hypergrapher.flove.core.designsystem.FlovePillTone
import com.hypergrapher.flove.core.designsystem.FloveTextArea
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FloveToastHost
import com.hypergrapher.flove.core.designsystem.ListGroup
import com.hypergrapher.flove.core.designsystem.ListRow
import com.hypergrapher.flove.core.designsystem.PhotoImage
import com.hypergrapher.flove.core.designsystem.SectionHeader
import com.hypergrapher.flove.core.designsystem.dashedBorder
import com.hypergrapher.flove.core.designsystem.rememberFloveToastState
import com.hypergrapher.flove.core.model.memories.Memory
import com.hypergrapher.flove.core.model.memories.MemoryPhoto
import com.hypergrapher.flove.core.model.memories.MemorySide
import com.hypergrapher.flove.core.ui.songs.LocalSongBook
import com.hypergrapher.flove.core.ui.songs.MomentSongCard
import com.hypergrapher.flove.core.ui.songs.SongWithMoment
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import com.hypergrapher.flove.core.designsystem.R as DesignR

/** The sheets over the memory detail: the menu, the delete confirmation and my side. */
internal enum class DetailSheet { Menu, Delete, Side }

/** A side can hold this many characters (the server rule of `set_memory_side`). */
internal const val SIDE_MAX = 2000

/** The memory detail (M11, mockup `12-memory.html`): the cover with its photos, the title, and both sides. */
@Suppress("LongMethod") // one route wires the state, the effects and the sheets; the sheets are in MemoryDetailSheets
@Composable
fun MemoryDetailRoute(
    memoryId: String,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onOpenPhoto: (Int) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: MemoryDetailViewModel = hiltViewModel(),
) {
    LaunchedEffect(memoryId) { viewModel.open(memoryId) }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.onStart() }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val toast = rememberFloveToastState()
    val locale = LocalConfiguration.current.locales[0]
    var sheet by rememberSaveable { mutableStateOf<DetailSheet?>(null) }
    var sideDraft by rememberSaveable(memoryId) { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val saveFailed = stringResource(R.string.memory_side_save_failed)
    val deleteFailed = stringResource(R.string.memory_delete_failed)
    val askFailed = stringResource(R.string.memory_ask_failed)
    val askLimit = stringResource(R.string.memory_ask_limit, state.partnerName)
    val askSent = stringResource(R.string.memory_ask_sent, state.partnerName)
    val askConflict = stringResource(R.string.memory_ask_conflict, state.partnerName)
    val gone = stringResource(R.string.memory_gone)

    LaunchedEffect(state.gone) {
        if (state.gone) {
            toast.show(gone)
            onBack()
        }
    }

    Box(modifier.fillMaxSize().background(FloveTheme.colors.bg)) {
        MemoryDetailContent(
            state = state,
            locale = locale,
            onBack = onBack,
            onMore = { sheet = DetailSheet.Menu },
            onOpenPhoto = onOpenPhoto,
            onWriteSide = {
                sideDraft = state.memory?.let { m -> state.myId?.let { m.sideOf(it)?.body } }.orEmpty()
                sheet = DetailSheet.Side
            },
            onAskPartner = {
                scope.launch {
                    when (val result = viewModel.askPartner(memoryId)) {
                        is Outcome.Success -> {
                            toast.show(askSent)
                        }

                        is Outcome.Failure -> {
                            toast.show(
                                when (result.error) {
                                    is FloveError.LimitReached -> askLimit
                                    FloveError.Conflict -> askConflict
                                    else -> askFailed
                                },
                            )
                        }
                    }
                }
            },
            onRetryUpload = { viewModel.retryUpload(memoryId) },
            onDismissOverLimit = { viewModel.dismissOverLimit(memoryId) },
        )
        FloveToastHost(toast, accent = FloveTheme.colors.violet2)
    }

    val memory = state.memory
    if (memory != null) {
        MemoryDetailSheets(
            sheet = sheet,
            busy = busy,
            sideDraft = sideDraft,
            onSideDraft = { sideDraft = it.take(SIDE_MAX) },
            onDismiss = { sheet = null },
            onOpenDelete = { sheet = DetailSheet.Delete },
            onEdit = {
                sheet = null
                onEdit()
            },
            onDelete = {
                busy = true
                scope.launch {
                    val result = viewModel.delete(memory.id)
                    busy = false
                    // On success the memory leaves the list and this screen closes (state.gone).
                    if (result is Outcome.Failure) {
                        sheet = null
                        toast.show(deleteFailed)
                    }
                }
            },
            onSaveSide = {
                busy = true
                scope.launch {
                    val result = viewModel.saveSide(memory.id, sideDraft.trim())
                    busy = false
                    if (result is Outcome.Success) {
                        sheet = null
                    } else {
                        toast.show(saveFailed)
                    }
                }
            },
        )
    }
}

/** The memory detail's sheets: the menu, the delete confirmation and the editor for my side. */
@Composable
private fun MemoryDetailSheets(
    sheet: DetailSheet?,
    busy: Boolean,
    sideDraft: String,
    onSideDraft: (String) -> Unit,
    onDismiss: () -> Unit,
    onOpenDelete: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onSaveSide: () -> Unit,
) {
    when (sheet) {
        DetailSheet.Menu -> {
            FloveBottomSheet(onDismiss = onDismiss) {
                ListGroup {
                    ListRow(
                        title = stringResource(R.string.memory_edit),
                        icon = FloveIcons.PenLine,
                        onClick = onEdit,
                    )
                    ListRow(
                        title = stringResource(R.string.memory_delete),
                        icon = FloveIcons.Trash2,
                        danger = true,
                        divider = false,
                        onClick = onOpenDelete,
                    )
                }
            }
        }

        DetailSheet.Delete -> {
            FloveBottomSheet(onDismiss = { if (!busy) onDismiss() }) {
                Text(
                    stringResource(R.string.memory_delete_title),
                    style = FloveTheme.type.heading,
                    color = FloveTheme.colors.text,
                )
                Text(
                    stringResource(R.string.memory_delete_body),
                    style = FloveTheme.type.body,
                    color = FloveTheme.colors.text2,
                    modifier = Modifier.padding(top = FloveTheme.spacing.s2),
                )
                FloveButton(
                    text = stringResource(R.string.memory_delete),
                    onClick = onDelete,
                    variant = FloveButtonVariant.Danger,
                    loading = busy,
                    modifier = Modifier.fillMaxWidth().padding(top = FloveTheme.spacing.s5),
                )
                FloveButton(
                    text = stringResource(DesignR.string.action_cancel),
                    onClick = onDismiss,
                    variant = FloveButtonVariant.Ghost,
                    modifier = Modifier.fillMaxWidth().padding(top = FloveTheme.spacing.s2),
                )
            }
        }

        DetailSheet.Side -> {
            FloveBottomSheet(onDismiss = onDismiss) {
                Text(
                    stringResource(R.string.memory_side_mine),
                    style = FloveTheme.type.heading,
                    color = FloveTheme.colors.text,
                )
                FloveTextArea(
                    value = sideDraft,
                    onValueChange = onSideDraft,
                    label = stringResource(R.string.memory_side_mine),
                    placeholder = stringResource(R.string.memory_side_hint),
                    maxLength = SIDE_MAX,
                    modifier = Modifier.fillMaxWidth().padding(top = FloveTheme.spacing.s4),
                )
                FloveButton(
                    text = stringResource(R.string.memory_side_save),
                    onClick = onSaveSide,
                    enabled = sideDraft.isNotBlank(),
                    loading = busy,
                    modifier = Modifier.fillMaxWidth().padding(top = FloveTheme.spacing.s4),
                )
            }
        }

        null -> {}
    }
}

/** The memory detail without its state: cover, title, sides and footer (stateless for the screenshot tests). */
@Composable
fun MemoryDetailContent(
    state: MemoryDetailState,
    locale: Locale,
    onBack: () -> Unit,
    onMore: () -> Unit,
    onOpenPhoto: (Int) -> Unit,
    onWriteSide: () -> Unit,
    onAskPartner: () -> Unit,
    modifier: Modifier = Modifier,
    onRetryUpload: () -> Unit = {},
    onDismissOverLimit: () -> Unit = {},
) {
    val c = FloveTheme.colors
    val spacing = FloveTheme.spacing
    val memory = state.memory
    val scroll = rememberScrollState()
    Box(modifier.fillMaxSize().background(c.bg)) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
            Box(Modifier.fillMaxWidth().height(FloveTheme.sizes.memoryCover)) {
                if (memory != null) {
                    CoverPhoto(
                        photo = memory.cover,
                        urls = state.urls,
                        modifier = Modifier.matchParentSize(),
                        contentDescription = stringResource(R.string.memory_cover_cd, memory.title),
                        full = true,
                    )
                } else {
                    Box(Modifier.matchParentSize().background(FloveBrushes.night))
                }
                Box(Modifier.matchParentSize().background(FloveBrushes.coverFade))
                if (memory != null && memory.photos.size > 1) {
                    CoverThumbs(
                        photos = memory.photos,
                        urls = state.urls,
                        onOpen = onOpenPhoto,
                        modifier =
                            Modifier
                                .align(
                                    Alignment.BottomStart,
                                ).padding(start = spacing.screen, bottom = spacing.s6),
                    )
                }
            }
            if (memory != null) {
                DetailBody(
                    memory,
                    state,
                    locale,
                    onWriteSide = onWriteSide,
                    onAskPartner = onAskPartner,
                    onRetryUpload = onRetryUpload,
                    onDismissOverLimit = onDismissOverLimit,
                )
            }
            Spacer(Modifier.navigationBarsPadding().height(spacing.s10))
        }
        TopActions(
            canEdit = state.isCreator,
            onBack = onBack,
            onMore = onMore,
            modifier = Modifier.align(Alignment.TopStart).statusBarsPadding().padding(horizontal = spacing.s3),
        )
    }
}

@Composable
private fun DetailBody(
    memory: Memory,
    state: MemoryDetailState,
    locale: Locale,
    onWriteSide: () -> Unit,
    onAskPartner: () -> Unit,
    onRetryUpload: () -> Unit,
    onDismissOverLimit: () -> Unit,
) {
    val c = FloveTheme.colors
    val spacing = FloveTheme.spacing
    val partnerSide = state.partnerId?.let { id -> memory.sideOf(id) }
    val mySide = state.myId?.let { id -> memory.sideOf(id) }
    Column(Modifier.fillMaxWidth().padding(horizontal = spacing.screen)) {
        Text(memory.title, style = FloveTheme.type.title, color = c.text)
        FlowPills(memory, state, locale)
        UploadNotices(state, onRetryUpload, onDismissOverLimit)
        val song = LocalSongBook.current.song(memory.songId)
        SongWithMoment(song)
        if (song != null) {
            MomentSongCard(
                stringResource(R.string.memory_song_heading),
                song,
                Modifier.fillMaxWidth().padding(top = spacing.s4),
            )
        }
        SectionHeader(
            title = stringResource(R.string.memory_sides_title),
            modifier = Modifier.padding(top = spacing.s6),
        )
        if (partnerSide != null) {
            SideCard(
                edge = c.rose,
                tone = AvatarTone.Partner,
                initial = state.partnerName.take(1),
                name = state.partnerName,
                date = MemoryFormat.monthDay(partnerSide.updatedDay(), locale),
                body = partnerSide.body,
                modifier = Modifier.padding(top = spacing.s3),
            )
        } else {
            WaitingCard(
                edge = c.rose,
                text = stringResource(R.string.memory_side_partner_empty, state.partnerName),
                actionText = stringResource(R.string.memory_side_ask, state.partnerName),
                actionIcon = FloveIcons.Bell,
                onAction = onAskPartner,
                modifier = Modifier.padding(top = spacing.s3),
            )
        }
        if (mySide != null) {
            SideCard(
                edge = c.indigo,
                tone = AvatarTone.Me,
                initial = state.myName.take(1),
                name = stringResource(R.string.memory_side_mine),
                date = MemoryFormat.monthDay(mySide.updatedDay(), locale),
                body = mySide.body,
                onClick = onWriteSide,
                modifier = Modifier.padding(top = spacing.s3),
            )
        } else {
            WaitingCard(
                edge = c.indigo,
                text = stringResource(R.string.memory_side_mine_empty, state.partnerName),
                actionText = stringResource(R.string.memory_side_write),
                actionIcon = FloveIcons.PenLine,
                onAction = onWriteSide,
                modifier = Modifier.padding(top = spacing.s3),
            )
        }
        FloveCard(
            modifier = Modifier.fillMaxWidth().padding(top = spacing.s4),
            variant = FloveCardVariant.Flat,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(FloveIcons.Bell, contentDescription = null, tint = c.violet2, modifier = Modifier.size(spacing.s5))
                Spacer(Modifier.width(spacing.s3))
                Text(
                    stringResource(R.string.memory_repeat_footer, MemoryFormat.monthDay(memory.happenedOn, locale)),
                    style = FloveTheme.type.small,
                    color = c.text2,
                )
            }
        }
    }
}

/** The date and place pills under the title, and the upload progress while photos are still on their way. */
@Composable
private fun FlowPills(
    memory: Memory,
    state: MemoryDetailState,
    locale: Locale,
) {
    androidx.compose.foundation.layout.FlowRow(
        modifier = Modifier.fillMaxWidth().padding(top = FloveTheme.spacing.s3),
        horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
        verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
    ) {
        FlovePill(text = MemoryFormat.full(memory.happenedOn, locale), icon = FloveIcons.Calendar)
        memory.placeName?.takeIf { it.isNotBlank() }?.let { place ->
            FlovePill(text = place, icon = FloveIcons.MapPin)
        }
        state.uploading?.let { progress ->
            FlovePill(
                text = stringResource(R.string.memory_uploading, progress.done, progress.total),
                tone = FlovePillTone.Violet,
                icon = FloveIcons.Clock,
            )
        }
    }
}

/** Photos that wait on the phone after a failed upload (with "Try again"), and photos the limit did not take. */
@Composable
private fun UploadNotices(
    state: MemoryDetailState,
    onRetry: () -> Unit,
    onDismissOverLimit: () -> Unit,
) {
    val c = FloveTheme.colors
    val spacing = FloveTheme.spacing
    if (state.uploadStalled && state.isCreator) {
        FloveCard(
            modifier = Modifier.fillMaxWidth().padding(top = spacing.s4),
            variant = FloveCardVariant.Flat,
        ) {
            Text(stringResource(R.string.memory_upload_stalled), style = FloveTheme.type.small, color = c.text)
            FloveButton(
                text = stringResource(R.string.memory_upload_retry),
                onClick = onRetry,
                variant = FloveButtonVariant.Soft,
                leadingIcon = FloveIcons.Send,
                modifier = Modifier.fillMaxWidth().padding(top = spacing.s3),
            )
        }
    }
    if (state.overLimit > 0 && state.isCreator) {
        FloveCard(
            modifier = Modifier.fillMaxWidth().padding(top = spacing.s4),
            variant = FloveCardVariant.Flat,
        ) {
            Text(
                pluralStringResource(R.plurals.memory_photos_over_limit, state.overLimit, state.overLimit),
                style = FloveTheme.type.small,
                color = c.text,
            )
            FloveButton(
                text = stringResource(DesignR.string.action_ok),
                onClick = onDismissOverLimit,
                variant = FloveButtonVariant.Ghost,
                modifier = Modifier.fillMaxWidth().padding(top = spacing.s3),
            )
        }
    }
}

/** One side as a card with its writer's colour on the left edge (mockup `.side`). */
@Composable
private fun SideCard(
    edge: Color,
    tone: AvatarTone,
    initial: String,
    name: String,
    date: String,
    body: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val c = FloveTheme.colors
    val spacing = FloveTheme.spacing
    FloveCard(modifier.fillMaxWidth(), accent = edge, edge = true, onClick = onClick) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(initial, size = AvatarSize.Xs, tone = tone)
                Spacer(Modifier.width(spacing.s2))
                Text(
                    name,
                    style = FloveTheme.type.small.copy(fontWeight = FontWeight.Bold),
                    color = c.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(date, style = FloveTheme.type.caption, color = c.text3)
            }
            Text(body, style = FloveTheme.type.body, color = c.text, modifier = Modifier.padding(top = spacing.s2))
        }
    }
}

/** Content with a 3 dp stripe of [edge] down its left side (the writer's colour, mockup `.side.me`/`.side.them`). */
@Composable
private fun EdgedContent(
    edge: Color,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Column(Modifier.fillMaxWidth().padding(FloveTheme.spacing.s4), content = content)
        CardEdge(SolidColor(edge))
    }
}

/** A side nobody has written yet: a dashed card with one soft button, never a blank gap (mockup `.side` dashed). */
@Composable
private fun WaitingCard(
    edge: Color,
    text: String,
    actionText: String,
    actionIcon: androidx.compose.ui.graphics.vector.ImageVector,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    val spacing = FloveTheme.spacing
    val shape = RoundedCornerShape(FloveTheme.radii.xl)
    Box(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.card)
            .dashedBorder(shape, c.line2),
    ) {
        EdgedContent(edge) {
            Text(text, style = FloveTheme.type.small, color = c.text2)
            FloveButton(
                text = actionText,
                onClick = onAction,
                variant = FloveButtonVariant.Soft,
                leadingIcon = actionIcon,
                modifier = Modifier.fillMaxWidth().padding(top = spacing.s3),
            )
        }
    }
}

/** The photos as thumbnails on the cover; more than two photos show two and a "+N" for the rest (mockup `.thumbs`). */
@Composable
private fun CoverThumbs(
    photos: List<MemoryPhoto>,
    urls: Map<String, String>,
    onOpen: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    val spacing = FloveTheme.spacing
    val thumb: Dp = FloveTheme.sizes.memoryThumb
    val shape = RoundedCornerShape(FloveTheme.radii.sm)
    val shown = if (photos.size > MAX_THUMBS) photos.take(MAX_THUMBS - 1) else photos
    val rest = photos.size - shown.size
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(spacing.s2)) {
        shown.forEachIndexed { index, photo ->
            PhotoImage(
                model = urls[photo.smallPath],
                cacheKey = photoCacheKey(photo.smallPath, full = false),
                modifier =
                    Modifier
                        .size(thumb)
                        .border(2.dp, c.onAccent.copy(alpha = 0.6f), shape)
                        .clickable(role = Role.Button) { onOpen(index) },
                contentDescription = stringResource(R.string.memory_photo_open_cd, index + 1, photos.size),
                shape = shape,
            )
        }
        if (rest > 0) {
            Box(
                Modifier
                    .size(thumb)
                    .clip(shape)
                    .background(c.bg.copy(alpha = 0.5f))
                    .border(2.dp, c.onAccent.copy(alpha = 0.6f), shape)
                    .clickable(role = Role.Button) { onOpen(shown.size) },
                contentAlignment = Alignment.Center,
            ) {
                Text("+$rest", style = FloveTheme.type.badge, color = c.onAccent)
            }
        }
    }
}

/** The back and menu buttons over the cover. The menu is only offered to the creator. */
@Composable
private fun TopActions(
    canEdit: Boolean,
    onBack: () -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        FloveIconButton(
            icon = FloveIcons.ChevronLeft,
            contentDescription = stringResource(DesignR.string.cd_back),
            onClick = onBack,
            filled = true,
            tint = c.onAccent,
        )
        if (canEdit) {
            FloveIconButton(
                icon = FloveIcons.MoreVertical,
                contentDescription = stringResource(DesignR.string.cd_more),
                onClick = onMore,
                filled = true,
                tint = c.onAccent,
            )
        }
    }
}

private fun MemorySide.updatedDay(): LocalDate = updatedAt.atZone(ZoneId.systemDefault()).toLocalDate()

private const val MAX_THUMBS = 3
