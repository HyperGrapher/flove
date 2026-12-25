package com.hypergrapher.flove.feature.devtools

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.designsystem.Avatar
import com.hypergrapher.flove.core.designsystem.AvatarPair
import com.hypergrapher.flove.core.designsystem.AvatarSize
import com.hypergrapher.flove.core.designsystem.AvatarTone
import com.hypergrapher.flove.core.designsystem.BigLoveButton
import com.hypergrapher.flove.core.designsystem.BrandMark
import com.hypergrapher.flove.core.designsystem.CodeField
import com.hypergrapher.flove.core.designsystem.CodeTiles
import com.hypergrapher.flove.core.designsystem.CoupleHeader
import com.hypergrapher.flove.core.designsystem.DateDivider
import com.hypergrapher.flove.core.designsystem.DatePill
import com.hypergrapher.flove.core.designsystem.DayDivider
import com.hypergrapher.flove.core.designsystem.Dot
import com.hypergrapher.flove.core.designsystem.DotTone
import com.hypergrapher.flove.core.designsystem.EmptyState
import com.hypergrapher.flove.core.designsystem.FloveBadge
import com.hypergrapher.flove.core.designsystem.FloveBrushes
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveCardVariant
import com.hypergrapher.flove.core.designsystem.FloveChip
import com.hypergrapher.flove.core.designsystem.FloveDatePickerDialog
import com.hypergrapher.flove.core.designsystem.FloveIconButton
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FlovePill
import com.hypergrapher.flove.core.designsystem.FlovePillTone
import com.hypergrapher.flove.core.designsystem.FloveSearchField
import com.hypergrapher.flove.core.designsystem.FloveSheetSurface
import com.hypergrapher.flove.core.designsystem.FloveSwitch
import com.hypergrapher.flove.core.designsystem.FloveTabBar
import com.hypergrapher.flove.core.designsystem.FloveTabItem
import com.hypergrapher.flove.core.designsystem.FloveTextArea
import com.hypergrapher.flove.core.designsystem.FloveTextField
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FloveToastHost
import com.hypergrapher.flove.core.designsystem.FloveTopBar
import com.hypergrapher.flove.core.designsystem.GlassSurface
import com.hypergrapher.flove.core.designsystem.GoogleGIcon
import com.hypergrapher.flove.core.designsystem.GradientText
import com.hypergrapher.flove.core.designsystem.HeartBurst
import com.hypergrapher.flove.core.designsystem.HeartRating
import com.hypergrapher.flove.core.designsystem.HeartRow
import com.hypergrapher.flove.core.designsystem.HeroBackground
import com.hypergrapher.flove.core.designsystem.IconTile
import com.hypergrapher.flove.core.designsystem.ListGroup
import com.hypergrapher.flove.core.designsystem.ListRow
import com.hypergrapher.flove.core.designsystem.LockedStrip
import com.hypergrapher.flove.core.designsystem.Mood
import com.hypergrapher.flove.core.designsystem.MoodGrid
import com.hypergrapher.flove.core.designsystem.OptionRow
import com.hypergrapher.flove.core.designsystem.OtpField
import com.hypergrapher.flove.core.designsystem.PagerDots
import com.hypergrapher.flove.core.designsystem.PhotoImage
import com.hypergrapher.flove.core.designsystem.PhotoRemoveButton
import com.hypergrapher.flove.core.designsystem.ProgressBar
import com.hypergrapher.flove.core.designsystem.ProgressRing
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.SceneArt
import com.hypergrapher.flove.core.designsystem.SectionHeader
import com.hypergrapher.flove.core.designsystem.SegmentedControl
import com.hypergrapher.flove.core.designsystem.SkeletonBox
import com.hypergrapher.flove.core.designsystem.SpaceTile
import com.hypergrapher.flove.core.designsystem.StatTile
import com.hypergrapher.flove.core.designsystem.StreakDayState
import com.hypergrapher.flove.core.designsystem.StreakWeek
import com.hypergrapher.flove.core.designsystem.StreakWeekDay
import com.hypergrapher.flove.core.designsystem.WarmIconTile
import com.hypergrapher.flove.core.designsystem.color
import com.hypergrapher.flove.core.designsystem.dashedBorder
import com.hypergrapher.flove.core.designsystem.icon
import com.hypergrapher.flove.core.designsystem.rememberFloveToastState
import com.hypergrapher.flove.core.designsystem.revealBlur
import com.hypergrapher.flove.core.model.ActivityType
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Sections of the gallery; each one is also rendered on its own by the screenshot tests. */
enum class GallerySection(
    val title: String,
) {
    Foundations("Colours, gradients and type"),
    Buttons("Buttons"),
    CardsAndPills("Cards, pills, chips and badges"),
    People("Avatars and progress"),
    Inputs("Inputs"),
    Selection("Selection"),
    Moods("Moods and rating"),
    Lists("Lists and tiles"),
    Streak("Streak and Us"),
    Navigation("Top bar and tab bar"),
    Feedback("Feedback, sheets and empty states"),
    Photos("Photos, dates and dashed outlines"),
    Icons("Icons"),
    Brand("Brand: mark, hero and pager dots"),
    Scenes("Scenes, heroes and card parts"),
    Questions("Daily questions"),
    GamesMarks("Games: type marks at rest and at four moments"),
    GamesExplore("Games: Explore"),
    GamesDecks("Games: decks and story"),
    GamesPlay("Games: answering"),
    GamesPicked("Games: picked, Deep Talk and waiting"),
    GamesReveal("Games: reveal"),
    GamesMotionFrames("Games: frames of the flip and the bursts"),
    GamesResults("Games: results"),
    GamesPages("Games: type page, intro and pick"),
    GamesSummary("Games: results page"),
    GamesSamePage("Games: Same Page"),
    GamesWishes("Games: Wish List"),
    GamesGrow("Games: Grow Together"),
    GamesLearned("Games: what we've learned and the history charts"),
    ExtrasDoors("Extras: Beyond games"),
    ExtrasDates("Extras: date ideas"),
    ExtrasCup("Extras: cups"),
    ExtrasBucket("Extras: bucket list"),
    ExtrasCalm("Extras: check-in and repair guide"),
    Location("Location: the lock, choices and the map"),
    Songs("Songs: covers, the record player and rows"),
    Player("Songs: the player"),
    Hum("Songs: Hum it"),
    GuessSong("Songs: Guess the song, Who sent it?"),
    Listen("Songs: Listen together"),
}

/** Every component in every state. Reachable from the "Flove Gallery" launcher icon in debug builds. */
@Composable
fun ComponentGalleryScreen(modifier: Modifier = Modifier) {
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .background(FloveTheme.colors.bg)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState()),
    ) {
        GallerySection.entries.forEach { GallerySectionContent(it) }
    }
}

@Suppress("CyclomaticComplexMethod") // a table: one line per section
@Composable
fun GallerySectionContent(
    section: GallerySection,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = FloveTheme.spacing.screen, vertical = FloveTheme.spacing.s4),
        verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s4),
    ) {
        Text(section.title.uppercase(), style = FloveTheme.type.eyebrow, color = FloveTheme.colors.violet2)
        when (section) {
            GallerySection.Foundations -> Foundations()
            GallerySection.Buttons -> Buttons()
            GallerySection.CardsAndPills -> CardsAndPills()
            GallerySection.People -> People()
            GallerySection.Inputs -> Inputs()
            GallerySection.Selection -> Selection()
            GallerySection.Moods -> Moods()
            GallerySection.Lists -> Lists()
            GallerySection.Streak -> Streak()
            GallerySection.Navigation -> Navigation()
            GallerySection.Feedback -> Feedback()
            GallerySection.Photos -> Photos()
            GallerySection.Icons -> Icons()
            GallerySection.Brand -> Brand()
            GallerySection.Scenes -> ScenesGallery()
            GallerySection.Location -> LocationGallery()
            GallerySection.Songs -> SongsGallery()
            GallerySection.Player -> PlayerGallery()
            GallerySection.Hum -> HumGallery()
            GallerySection.GuessSong -> GuessSongGallery()
            GallerySection.Listen -> ListenGallery()
            GallerySection.Questions -> QuestionsGallery()
            else -> GamesSectionContent(section)
        }
    }
}

@Composable
private fun Swatch(
    name: String,
    color: Color,
) {
    Column(Modifier.size(width = 76.dp, height = 62.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(36.dp)
                .background(color, RoundedCornerShape(FloveTheme.radii.sm)),
        )
        Text(name, style = FloveTheme.type.caption, color = FloveTheme.colors.text2, maxLines = 1)
    }
}

@Composable
private fun Foundations() {
    val c = FloveTheme.colors
    TokenFlowRow {
        listOf(
            "bg" to c.bg,
            "bg2" to c.bg2,
            "surface" to c.surface,
            "card" to c.card,
            "card2" to c.card2,
            "rose" to c.rose,
            "violet" to c.violet,
            "violet2" to c.violet2,
            "blush" to c.blush,
            "peach" to c.peach,
            "mint" to c.mint,
            "amber" to c.amber,
            "sky" to c.sky,
            "error" to c.error,
            "text" to c.text,
            "text2" to c.text2,
            "text3" to c.text3,
        ).forEach { (name, color) -> Swatch(name, color) }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2)) {
        val brushes = listOf("love" to FloveBrushes.love, "warm" to FloveBrushes.warm, "night" to FloveBrushes.night)
        brushes.forEach { (name, brush) ->
            Box(
                Modifier
                    .weight(1f)
                    .height(48.dp)
                    .background(brush, RoundedCornerShape(FloveTheme.radii.md)),
                contentAlignment = Alignment.Center,
            ) { Text(name, style = FloveTheme.type.small, color = c.onAccent) }
        }
    }
    TokenFlowRow {
        ActivityType.entries.forEach { Swatch(it.name.lowercase(), it.color) }
    }
    val t = FloveTheme.type
    Text("Hero Größe Ärger", style = t.hero, color = c.text)
    GradientText("Zusammen, Erinnerungen", style = t.title)
    Text("Title Straße über Öl", style = t.title, color = c.text)
    Text("Heading Müde Schätze", style = t.heading, color = c.text)
    Text("Section Gemeinsame Momente", style = t.section, color = c.text)
    Text("Body: Wie war dein Tag? Erzähl mir etwas Schönes, ß ä ö ü ğ ı İ ş ç.", style = t.body, color = c.text2)
    Text("Label Weiter", style = t.label, color = c.text)
    Text("Small: Zuletzt gesehen vor 2 Std.", style = t.small, color = c.text2)
    Text("Caption: gestern, 22:41", style = t.caption, color = c.text3)
    Text("EYEBROW TEXT", style = t.eyebrow, color = c.violet2)
    Text("12 days", style = t.number, color = c.text)
}

@Composable
private fun Buttons() {
    FloveButtonVariant.entries.forEach { variant ->
        Row(
            horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FloveButtonSize.entries.forEach { size ->
                FloveButton(variant.name, onClick = {}, variant = variant, size = size)
            }
        }
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FloveButton("Send", onClick = {}, leadingIcon = FloveIcons.Send)
        FloveButton("Saving", onClick = {}, loading = true)
        FloveButton("Disabled", onClick = {}, enabled = false)
    }
    FloveButton("Continue", onClick = {}, size = FloveButtonSize.Large, modifier = Modifier.fillMaxWidth())
    Row(horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2)) {
        FloveIconButton(FloveIcons.Bell, "Notifications", onClick = {}, filled = true, badgeCount = 3)
        FloveIconButton(FloveIcons.Settings, "Settings", onClick = {})
        FloveIconButton(FloveIcons.Share2, "Share", onClick = {}, filled = true)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s4), verticalAlignment = Alignment.CenterVertically) {
        BigLoveButton("Love", onClick = {}, pulse = false)
        // the memories tab's add button: the same 56 dp, in a rounded square with a plus
        BigLoveButton(
            "Add a memory",
            onClick = {},
            pulse = false,
            icon = FloveIcons.Plus,
            shape = RoundedCornerShape(FloveTheme.radii.xl),
        )
    }
}

@Composable
private fun Photos() {
    val c = FloveTheme.colors
    val tile = RoundedCornerShape(FloveTheme.radii.md)
    Row(horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2), verticalAlignment = Alignment.CenterVertically) {
        // no model yet: a skeleton in the photo's frame
        PhotoImage(model = null, cacheKey = "gallery-loading", modifier = Modifier.size(92.dp), shape = tile)
        // a photo I can remove: the remove mark sits in the top-end corner
        Box(Modifier.size(92.dp)) {
            PhotoImage(model = null, cacheKey = "gallery-removable", modifier = Modifier.fillMaxSize(), shape = tile)
            PhotoRemoveButton(
                contentDescription = "Remove photo",
                onClick = {},
                modifier = Modifier.align(Alignment.TopEnd).padding(FloveTheme.spacing.s1),
            )
        }
        // the grid's add tile: a dashed outline, the plus in the middle
        Box(
            Modifier
                .size(92.dp)
                .clip(tile)
                .background(c.card)
                .dashedBorder(tile, c.line2),
            contentAlignment = Alignment.Center,
        ) {
            Icon(FloveIcons.Plus, contentDescription = null, tint = c.text2, modifier = Modifier.size(FloveTheme.spacing.s6))
        }
    }
    var pickingDate by remember { mutableStateOf(false) }
    FloveButton("Pick a date", onClick = { pickingDate = true }, variant = FloveButtonVariant.Tonal, leadingIcon = FloveIcons.Calendar)
    if (pickingDate) {
        FloveDatePickerDialog(
            initial = LocalDate.of(2026, 12, 6),
            maxDate = LocalDate.of(2026, 12, 20),
            onPicked = { pickingDate = false },
            onDismiss = { pickingDate = false },
        )
    }
}

@Composable
private fun CardsAndPills() {
    FloveCardVariant.entries.forEach { variant ->
        FloveCard(Modifier.fillMaxWidth(), variant = variant, onClick = {}) {
            Column(verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s1)) {
                Text(variant.name + " card", style = FloveTheme.type.section, color = FloveTheme.colors.text)
                Text("Cards hold one idea each.", style = FloveTheme.type.small, color = FloveTheme.colors.text2)
            }
        }
    }
    FloveCard(Modifier.fillMaxWidth(), variant = FloveCardVariant.Violet, scene = {
        SceneArt(Scene.Questions, size = FloveTheme.sizes.sceneCard)
    }) {
        Text(
            "Card with a scene",
            style = FloveTheme.type.section,
            color = FloveTheme.colors.text,
            modifier = Modifier.padding(end = 80.dp),
        )
    }
    Box(
        Modifier.fillMaxWidth().height(72.dp).background(FloveBrushes.night, RoundedCornerShape(FloveTheme.radii.lg)),
        contentAlignment = Alignment.Center,
    ) {
        GlassSurface {
            Text(
                "Glass surface",
                style = FloveTheme.type.small,
                color = FloveTheme.colors.text,
                modifier = Modifier.padding(FloveTheme.spacing.s3),
            )
        }
    }
    TokenFlowRow {
        FlovePillTone.entries.forEach { FlovePill(it.name, tone = it) }
        FlovePill("Waiting for Deniz", tone = FlovePillTone.Violet, icon = FloveIcons.Clock)
        FlovePill("18-day streak", tone = FlovePillTone.Amber, icon = FloveIcons.Flame)
        FlovePill("1 freeze left", icon = FloveIcons.Snowflake, iconTint = FloveTheme.colors.sky)
    }
    var selected by remember { mutableIntStateOf(0) }
    Row(horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2)) {
        listOf("All" to 12, "Needs you" to 3, "Memories" to null).forEachIndexed { i, (label, count) ->
            FloveChip(label, selected = selected == i, onClick = { selected = i }, count = count)
        }
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FloveBadge(3)
        FloveBadge(24)
        FloveBadge(120)
        DotTone.entries.forEach { Dot(tone = it) }
    }
    Box(Modifier.fillMaxWidth().height(44.dp)) {
        DatePill("Today", visible = true, modifier = Modifier.align(Alignment.Center))
    }
}

@Composable
private fun People() {
    Row(
        horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AvatarSize.entries.forEach { Avatar("B", size = it, tone = AvatarTone.Me) }
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AvatarSize.entries.forEach { Avatar("D", size = it, tone = AvatarTone.Partner, online = true) }
    }
    AvatarPair("B", "D", size = AvatarSize.Lg)
    ProgressBar(0.65f)
    Row(horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s4)) {
        ProgressRing(0.25f) { Text("1/4", style = FloveTheme.type.small, color = FloveTheme.colors.text) }
        ProgressRing(0.7f) { Text("70%", style = FloveTheme.type.small, color = FloveTheme.colors.text) }
        ProgressRing(1f) { Icon(FloveIcons.Check, null, Modifier.size(24.dp), tint = FloveTheme.colors.mint) }
    }
}

@Composable
private fun Inputs() {
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("burak@") }
    var pass by remember { mutableStateOf("hunter2") }
    var note by remember { mutableStateOf("Ich freue mich auf heute Abend.") }
    var code by remember { mutableStateOf("123") }
    FloveTextField(name, { name = it }, "Your name", Modifier.fillMaxWidth(), placeholder = "What should we call you?")
    FloveTextField(email, { email = it }, "Email", Modifier.fillMaxWidth(), error = "That email doesn't look right")
    FloveTextField(pass, { pass = it }, "Password", Modifier.fillMaxWidth(), password = true)
    FloveTextArea(note, { note = it }, "A line for tonight", Modifier.fillMaxWidth(), maxLength = 140)
    var query by remember { mutableStateOf("slow") }
    FloveSearchField(query, { query = it }, "Title or artist", "Clear", Modifier.fillMaxWidth())
    OtpField(code, { code = it })
    var invite by remember { mutableStateOf("M7") }
    CodeTiles("F4K9Q2")
    CodeField(invite, { invite = it.uppercase() })
}

@Composable
private fun Selection() {
    var option by remember { mutableIntStateOf(1) }
    listOf("Cuddle on the sofa", "Cook together", "Long walk").forEachIndexed { i, text ->
        OptionRow(text, selected = option == i, onClick = { option = i })
    }
    var on by remember { mutableStateOf(true) }
    Row(
        horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FloveSwitch(on, { on = it })
        FloveSwitch(!on, { on = !it })
        FloveSwitch(checked = true, onCheckedChange = {}, enabled = false)
    }
    var seg by remember { mutableIntStateOf(0) }
    SegmentedControl(listOf("English", "Deutsch", "System"), seg, { seg = it }, Modifier.fillMaxWidth())
}

@Composable
private fun Moods() {
    var mood by remember { mutableStateOf<Mood?>(Mood.Tired) }
    MoodGrid(mood, { mood = it })
    var rating by remember { mutableIntStateOf(4) }
    HeartRating(rating, { rating = it }, Modifier.fillMaxWidth())
    HeartRow(rating, Modifier.fillMaxWidth())
    HeartRow(0, Modifier.fillMaxWidth().revealBlur(locked = true))
}

@Composable
private fun Lists() {
    SectionHeader("Today", actionText = "See all", onAction = {})
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
        verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
    ) {
        ActivityType.entries.forEach { IconTile(it.icon, tint = it.color) }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3)) {
        IconTile(ActivityType.Letter.icon, tint = ActivityType.Letter.color, large = true)
        IconTile(ActivityType.Game.icon, tint = ActivityType.Game.color, large = true)
    }
    ListGroup {
        ListRow("Notifications", icon = FloveIcons.Bell, subtitle = "Daily reminder at 20:00", onClick = {})
        ListRow("Language", icon = FloveIcons.Languages, trailing = {
            Text("English", style = FloveTheme.type.small, color = FloveTheme.colors.text2)
        })
        ListRow("Share location", icon = FloveIcons.MapPin, trailing = { FloveSwitch(true, {}) })
        ListRow("Unpair", icon = FloveIcons.UserMinus, danger = true, divider = false, onClick = {})
    }
    DateDivider("Yesterday")
    DayDivider("Today", secondary = "Wed, Dec 16")
    LockedStrip("Deniz’s answers stay hidden until you answer")
}

@Composable
private fun Navigation() {
    FloveTopBar("Memories", subtitle = "42 moments", onBack = {}, actions = {
        FloveIconButton(FloveIcons.Search, "Search", onClick = {}, filled = true)
    })
    FloveTopBar(
        "Scrolled",
        scrolled = true,
        actions = { FloveIconButton(FloveIcons.MoreVertical, "More", onClick = {}) },
    )
    Box(Modifier.fillMaxWidth().height(110.dp).background(FloveBrushes.night)) {
        var selected by remember { mutableIntStateOf(2) }
        FloveTabBar(
            items =
                listOf(
                    FloveTabItem(FloveIcons.House, "Home"),
                    FloveTabItem(FloveIcons.Compass, "Explore"),
                    FloveTabItem(FloveIcons.Activity, "Feed", badgeCount = 3),
                    FloveTabItem(FloveIcons.Images, "Memories"),
                    FloveTabItem(FloveIcons.HeartHandshake, "Us"),
                ),
            selectedIndex = selected,
            onSelect = { selected = it },
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

@Composable
private fun Feedback() {
    EmptyState("Nothing here yet", "Your first memory will show up here.", Modifier.fillMaxWidth(), action = {
        FloveButton("Add a memory", onClick = {}, variant = FloveButtonVariant.Soft, leadingIcon = FloveIcons.Plus)
    })
    Row(
        horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SkeletonBox(Modifier.size(48.dp), RoundedCornerShape(50))
        Column(verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2)) {
            SkeletonBox(Modifier.size(180.dp, 14.dp))
            SkeletonBox(Modifier.size(120.dp, 12.dp))
        }
    }
    FloveSheetSurface {
        Text("Bottom sheet", style = FloveTheme.type.heading, color = FloveTheme.colors.text)
        Text(
            "Sheets sit on `surface` with 28 dp top corners.",
            style = FloveTheme.type.body,
            color = FloveTheme.colors.text2,
        )
    }
    val toast = rememberFloveToastState()
    val scope = rememberCoroutineScope()
    Box(Modifier.fillMaxWidth().height(150.dp)) {
        FloveButton("Show toast", onClick = {
            scope.launch { toast.show("Saved to your memories") }
        }, variant = FloveButtonVariant.Tonal)
        FloveToastHost(toast)
    }
    var burst by remember { mutableIntStateOf(0) }
    FloveButton("Heart burst", onClick = { burst++ }, variant = FloveButtonVariant.Soft, leadingIcon = FloveIcons.Heart)
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { HeartBurst(trigger = burst) }
}

@Composable
private fun Icons() {
    val icons =
        remember {
            FloveIcons::class.java.declaredMethods
                .filter {
                    it.name.startsWith("get") && it.parameterCount == 0 &&
                        it.returnType == androidx.compose.ui.graphics.vector.ImageVector::class.java
                }.sortedBy { it.name }
                .map {
                    it.name.removePrefix("get") to
                        (it.invoke(FloveIcons) as androidx.compose.ui.graphics.vector.ImageVector)
                }
        }
    TokenFlowRow {
        icons.forEach { (name, icon) ->
            Column(Modifier.size(width = 72.dp, height = 54.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(icon, null, Modifier.size(24.dp), tint = FloveTheme.colors.text)
                Text(
                    name,
                    style =
                        FloveTheme.type.caption.copy(
                            fontSize =
                                androidx.compose.ui.unit
                                    .TextUnit(8f, androidx.compose.ui.unit.TextUnitType.Sp),
                        ),
                    color = FloveTheme.colors.text3,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun Streak() {
    val c = FloveTheme.colors
    Text("Week strip: done, frozen, missed, today", style = FloveTheme.type.small, color = c.text2)
    StreakWeek(
        listOf(
            StreakWeekDay("M", StreakDayState.Done),
            StreakWeekDay("T", StreakDayState.Done),
            StreakWeekDay("W", StreakDayState.Today),
            StreakWeekDay("T", StreakDayState.Missed),
            StreakWeekDay("F", StreakDayState.Done),
            StreakWeekDay("S", StreakDayState.Frozen),
            StreakWeekDay("S", StreakDayState.Done),
        ),
    )
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s4)) {
        WarmIconTile(FloveIcons.Flame)
        Text("Warm tile for the streak", style = FloveTheme.type.small, color = c.text2)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3)) {
        SpaceTile(
            FloveIcons.Gift,
            c.rose,
            "Jar",
            Modifier.weight(1f),
            subtitle = "64 notes",
            onClick = {},
        )
        SpaceTile(
            FloveIcons.MapPin,
            c.sky,
            "Location",
            Modifier.weight(1f),
            subtitle = "Waiting for Deniz",
            premium = true,
            premiumText = "Premium",
            onClick = {},
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3)) {
        StatTile("412", "things done together", Modifier.weight(1f))
        StatTile("9/12", "answers matched", Modifier.weight(1f), accent = c.mint)
    }
    CoupleHeader("Burak", "Deniz", subtitle = "412 days together")
}

@Composable
private fun TokenFlowRow(content: @Composable () -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
        verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
    ) { content() }
}

@Composable
private fun Brand() {
    HeroBackground(Modifier.fillMaxWidth().height(260.dp).clip(RoundedCornerShape(FloveTheme.radii.xl))) {
        Column(
            Modifier.fillMaxWidth().padding(FloveTheme.spacing.s5),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s5),
        ) {
            BrandMark()
            PagerDots(count = 3, selected = 1)
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3), verticalAlignment = Alignment.CenterVertically) {
        FloveButton(
            "Continue with Google",
            onClick = {},
            variant = FloveButtonVariant.Light,
            leadingIcon = GoogleGIcon,
            leadingIconTint = Color.Unspecified,
        )
    }
}
