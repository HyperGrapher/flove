package com.hypergrapher.flove.feature.devtools

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.designsystem.AvatarSize
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.games.AnswerBubble
import com.hypergrapher.flove.core.designsystem.games.AreaSyncBar
import com.hypergrapher.flove.core.designsystem.games.AreaTag
import com.hypergrapher.flove.core.designsystem.games.BigDeckCard
import com.hypergrapher.flove.core.designsystem.games.BothFaces
import com.hypergrapher.flove.core.designsystem.games.ChoiceTiles
import com.hypergrapher.flove.core.designsystem.games.CoupleFaces
import com.hypergrapher.flove.core.designsystem.games.DebateRow
import com.hypergrapher.flove.core.designsystem.games.DeckCard
import com.hypergrapher.flove.core.designsystem.games.DeckLook
import com.hypergrapher.flove.core.designsystem.games.ExchangeCard
import com.hypergrapher.flove.core.designsystem.games.FlashPill
import com.hypergrapher.flove.core.designsystem.games.FlipCard
import com.hypergrapher.flove.core.designsystem.games.FoldCard
import com.hypergrapher.flove.core.designsystem.games.GameHero
import com.hypergrapher.flove.core.designsystem.games.GameOption
import com.hypergrapher.flove.core.designsystem.games.GameReaction
import com.hypergrapher.flove.core.designsystem.games.GameStep
import com.hypergrapher.flove.core.designsystem.games.GameTopBar
import com.hypergrapher.flove.core.designsystem.games.GameTypeCard
import com.hypergrapher.flove.core.designsystem.games.HeroPill
import com.hypergrapher.flove.core.designsystem.games.InPlayCard
import com.hypergrapher.flove.core.designsystem.games.KindNote
import com.hypergrapher.flove.core.designsystem.games.LearnedCard
import com.hypergrapher.flove.core.designsystem.games.LevelRow
import com.hypergrapher.flove.core.designsystem.games.LiveDot
import com.hypergrapher.flove.core.designsystem.games.MiniStrip
import com.hypergrapher.flove.core.designsystem.games.ModeCard
import com.hypergrapher.flove.core.designsystem.games.MoveHero
import com.hypergrapher.flove.core.designsystem.games.MyFace
import com.hypergrapher.flove.core.designsystem.games.ParticleBurst
import com.hypergrapher.flove.core.designsystem.games.ParticleKind
import com.hypergrapher.flove.core.designsystem.games.PartnerFace
import com.hypergrapher.flove.core.designsystem.games.PartnerPill
import com.hypergrapher.flove.core.designsystem.games.PickHero
import com.hypergrapher.flove.core.designsystem.games.PickOption
import com.hypergrapher.flove.core.designsystem.games.PlayedBox
import com.hypergrapher.flove.core.designsystem.games.PresenceStrip
import com.hypergrapher.flove.core.designsystem.games.PromptCard
import com.hypergrapher.flove.core.designsystem.games.PromptSide
import com.hypergrapher.flove.core.designsystem.games.QuoteCard
import com.hypergrapher.flove.core.designsystem.games.ReactionBar
import com.hypergrapher.flove.core.designsystem.games.ResultHeading
import com.hypergrapher.flove.core.designsystem.games.ResultHero
import com.hypergrapher.flove.core.designsystem.games.RevealAnswer
import com.hypergrapher.flove.core.designsystem.games.RevealBack
import com.hypergrapher.flove.core.designsystem.games.RevealDots
import com.hypergrapher.flove.core.designsystem.games.RevealFront
import com.hypergrapher.flove.core.designsystem.games.RungLadder
import com.hypergrapher.flove.core.designsystem.games.ScaleHearts
import com.hypergrapher.flove.core.designsystem.games.SealedBubble
import com.hypergrapher.flove.core.designsystem.games.SealedStack
import com.hypergrapher.flove.core.designsystem.games.SegmentProgress
import com.hypergrapher.flove.core.designsystem.games.SharedChip
import com.hypergrapher.flove.core.designsystem.games.StepList
import com.hypergrapher.flove.core.designsystem.games.StoryCard
import com.hypergrapher.flove.core.designsystem.games.StoryNumber
import com.hypergrapher.flove.core.designsystem.games.SyncRing
import com.hypergrapher.flove.core.designsystem.games.TimerRing
import com.hypergrapher.flove.core.designsystem.games.TwoWayPick
import com.hypergrapher.flove.core.designsystem.games.TypeMark
import com.hypergrapher.flove.core.designsystem.games.TypePlate
import com.hypergrapher.flove.core.designsystem.games.VerdictPill
import com.hypergrapher.flove.core.designsystem.games.VerdictTone
import com.hypergrapher.flove.core.designsystem.games.WaitingOrbit
import com.hypergrapher.flove.core.designsystem.games.WhoPicker
import com.hypergrapher.flove.core.designsystem.games.color
import com.hypergrapher.flove.core.designsystem.optionIcon
import com.hypergrapher.flove.core.model.games.GameType

private val faces = CoupleFaces("B", "D")

private val typeTexts =
    listOf(
        Triple("Love maps", "Know Me", "Answer for yourself, then guess each other."),
        Triple("Play and light preferences", "This or That", "Quick two-way picks. Laugh at your tiny debates."),
        Triple("Play and fondness", "Who's More Likely", "Point at each other, lovingly."),
        Triple("Love maps, fondness, meaning", "Deep Talk Ladder", "Climb from warm-up to real, one rung at a time."),
        Triple("Values, future, everyday life", "Same Page", "Place yourselves on the same map."),
        Triple("Affection, novelty, closeness", "Wish List", "Small wishes. Only shared yeses ever show."),
        Triple("All areas, done kindly", "Grow Together", "Celebrate what works. Pick one thing to grow."),
    )

private fun options(vararg options: Triple<String, String, String>) = options.map { (key, text, icon) -> GameOption(key, text, optionIcon(icon)) }

private val saturday =
    options(
        Triple("bed", "Still in bed, proudly", "bed"),
        Triple("out", "Out exploring", "compass"),
        Triple("project", "Deep in a project", "hammer"),
        Triple("us", "Making plans for us", "calendar-heart"),
    )

@Composable
@Suppress("CyclomaticComplexMethod") // one line per section
internal fun GamesSectionContent(section: GallerySection) {
    when (section) {
        GallerySection.GamesMarks -> GamesMarks()
        GallerySection.GamesExplore -> GamesExplore()
        GallerySection.GamesDecks -> GamesDecks()
        GallerySection.GamesPlay -> GamesPlay()
        GallerySection.GamesPicked -> GamesPicked()
        GallerySection.GamesReveal -> GamesReveal()
        GallerySection.GamesMotionFrames -> GamesMotionFrames()
        GallerySection.GamesResults -> GamesResults()
        GallerySection.GamesPages -> GamesPages()
        GallerySection.GamesSummary -> GamesSummary()
        GallerySection.GamesSamePage -> GamesSamePage()
        GallerySection.GamesWishes -> GamesWishes()
        GallerySection.GamesGrow -> GamesGrow()
        GallerySection.GamesLearned -> GamesLearned()
        GallerySection.ExtrasDoors -> ExtrasDoors()
        GallerySection.ExtrasDates -> ExtrasDates()
        GallerySection.ExtrasCup -> ExtrasCup()
        GallerySection.ExtrasBucket -> ExtrasBucket()
        GallerySection.ExtrasCalm -> ExtrasCalm()
        else -> Unit
    }
}

@Composable
private fun GamesMarks() {
    val moments = listOf(null, 0.1f, 0.3f, 0.5f, 0.7f)
    GameType.entries.forEach { type ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            moments.forEach { TypeMark(type, size = 64.dp, phase = it) }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { GameType.entries.forEach { TypePlate(it) } }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GamesExplore() {
    PresenceStrip(AnnotatedString("Deniz is here · 21:14 for Deniz"), "Play live", {})
    MoveHero(
        "Your move",
        "Deniz answered in Know Me",
        "8 prompts in Little Things wait for you.",
        "Open and play",
        faces,
        {},
    )
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        InPlayCard(GameType.KnowMe, "Little Things", AnnotatedString("Your turn · 5 of 8"), 0.6f, 1f, "", true, {})
        InPlayCard(GameType.DeepTalk, "Warm-up to Real", AnnotatedString("Waiting for Deniz"), 1f, 0.3f, "", false, {})
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        GameType.entries.forEachIndexed { i, type ->
            val (area, name, line) = typeTexts[i]
            GameTypeCard(type, area, name, line, "LIGHT", "DEEP", "2 decks · 1 free", "5 min", {}, dimmed = i == 5)
        }
    }
}

@Composable
private fun GamesDecks() {
    val open =
        DeckLook(
            GameType.KnowMe,
            "Know Me",
            "Little Things",
            "Everyday habits, comfort and funny self-knowledge",
            "deck-little-things",
            0.4f,
            "8 of 20 seen",
            "Light",
        )
    val locked =
        open.copy(
            title = "Inner Weather",
            description = "Stress signs, recharging, and how you like support and good news",
            artKey = null,
            seenFraction = 0f,
            seenLabel = "20 new",
            depthLabel = "Personal",
            lockedLabel = "Premium",
        )
    Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        DeckCard(open, {}, Modifier.weight(1f).fillMaxHeight())
        DeckCard(locked, {}, Modifier.weight(1f).fillMaxHeight())
    }
    Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        DeckCard(
            open.copy(type = GameType.DeepTalk, typeName = "Deep Talk", title = "Warm-up to Real", artKey = "deck-warm-up-to-real", newLabel = "New"),
            {},
            Modifier.weight(1f).fillMaxHeight(),
        )
        DeckCard(
            open.copy(type = GameType.ThisOrThat, typeName = "This or That", title = "Tiny Debates", artKey = null),
            {},
            Modifier.weight(1f).fillMaxHeight(),
        )
    }
    BigDeckCard(open, listOf("20 prompts", "Light", "Free"), {}) {
        Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FloveButton("See prompts", {}, variant = FloveButtonVariant.Tonal, size = FloveButtonSize.Small)
            FloveButton("Start a round", {}, size = FloveButtonSize.Small)
        }
    }
    StoryCard(
        listOf(StoryNumber("12", "rounds played"), StoryNumber("34", "things learned"), StoryNumber("4", "weeks in a row")),
        listOf(0.44f, 0.5f, 0.6f, 0.56f, 0.66f, 0.7f, 0.69f, 0.82f),
        "Oct",
        "Now",
        "In sync over time",
        {},
    )
}

@Composable
private fun GamesPlay() {
    val color = GameType.KnowMe.color
    var side by remember { mutableStateOf(PromptSide.Self) }
    var pick by remember { mutableStateOf<String?>("us") }
    var hearts by remember { mutableStateOf<Int?>(3) }
    var two by remember { mutableStateOf<String?>(null) }
    var who by remember { mutableStateOf<String?>("partner") }
    GameTopBar("Know Me", "Little Things · 3 of 8", "Close", {}, comfortLabel = "Comfort")
    SegmentProgress(2, 8, color, "")
    PartnerPill(AnnotatedString("Deniz finished. Their answers open when you do."), faces)
    PromptCard(
        GameType.KnowMe,
        side,
        "a",
        "Your answer",
        "Your free Saturday, no plans. By noon you are…",
        faces = faces,
        tag = { AreaTag("Love map", 1, color, "") },
    )
    ChoiceTiles(saturday, pick, { pick = it }, color)
    PromptCard(
        GameType.KnowMe,
        PromptSide.Guess,
        "a",
        "Guess Deniz",
        "Deniz's free Saturday, no plans. By noon Deniz is…",
        faces = faces,
        hint = "What did we do the last time?",
    )
    ScaleHearts(hearts, { hearts = it }, "Not at all", "Very much", { "$it of 5" })
    FloveButton("Turn the card", { side = if (side == PromptSide.Self) PromptSide.Guess else PromptSide.Self }, variant = FloveButtonVariant.Tonal)
    val (first, second) =
        options(Triple("talk", "Talk it out now", "messages-square"), Triple("sleep", "Sleep on it first", "moon"))
    TwoWayPick(first, second, two, { two = it }, "or", timer = { TimerRing({ 0.6f }, GameType.ThisOrThat.color) })
    WhoPicker(faces, "Me", "Deniz", "Both of us", who, { who = it }, GameType.MostLikely.color)
}

@Composable
private fun GamesPicked() {
    val (first, second) = options(Triple("mountains", "Mountains", "mountain"), Triple("sea", "Sea", "waves"))
    Box {
        TwoWayPick(first, second, "sea", {}, "or", marks = { if (it == "sea") BothFaces(faces) })
        FlashPill("Same pick!")
    }
    RungLadder(listOf("Warm-up", "Closer", "Deep"), 1)
    AnswerBubble("The smell of rain on warm streets. We always ran outside.", "You", mine = true)
    AnswerBubble("My grandmother's kitchen, and the radio that never stopped.", "Deniz", mine = false, index = 1)
    SealedBubble(AnnotatedString("Deniz wrote something. It opens when you answer."))
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        WaitingOrbit(GameType.KnowMe, faces)
        SealedStack(8)
    }
}

@Composable
private fun SampleBack(actions: @Composable () -> Unit) =
    RevealBack(
        "Your free Saturday, no plans. By noon you are…",
        { VerdictPill("In sync", VerdictTone.Match) },
        listOf(
            RevealAnswer("Deniz", "Out exploring", mine = false, hit = true, icon = optionIcon("compass")),
            RevealAnswer("Your guess", "Out exploring", mine = true, hit = true, icon = optionIcon("compass")),
            RevealAnswer("You", "Still in bed, proudly", mine = true, icon = optionIcon("bed")),
            RevealAnswer("Deniz guessed", "Deep in a project", mine = false, icon = optionIcon("hammer")),
        ),
        faces,
        hint = "Where would you two go this Saturday?",
        actions = actions,
    )

@Composable
private fun GamesReveal() {
    var flipped by remember { mutableStateOf(false) }
    var mine by remember { mutableStateOf<GameReaction?>(GameReaction.Laugh) }
    var burst by remember { mutableIntStateOf(0) }
    val question = "Your free Saturday, no plans. By noon you are…"
    val back: @Composable () -> Unit = {
        SampleBack {
            ReactionBar(
                mine,
                GameReaction.Love,
                { mine = if (mine == it) null else it },
                { it.name },
                "Tell me more",
                {},
                faces,
            )
        }
    }
    Box {
        FlipCard(
            flipped,
            {
                RevealFront(question, "Tap to flip together", faces, GameType.KnowMe.color, {
                    flipped = true
                    burst++
                })
            },
            back,
        )
        ParticleBurst(ParticleKind.Hearts, burst, Modifier.matchParentSize(), startDelayMillis = 500)
    }
    RevealDots(2, listOf(true, false, true, null, null, null, null, null), GameType.KnowMe.color, "")
    back()
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        VerdictPill("So close", VerdictTone.Close)
        VerdictPill("Now you know", VerdictTone.New)
        VerdictPill("Both ME", VerdictTone.Fun)
    }
}

/** Frames of the moving parts side by side, so each can be checked without a video. */
@Composable
private fun GamesMotionFrames() {
    val question = "Your free Saturday, no plans. By noon you are…"
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        listOf(30f, 75f).forEach { angle ->
            FlipCard(
                flipped = false,
                front = { RevealFront(question, "Tap to flip", faces, GameType.KnowMe.color, {}) },
                back = {},
                modifier = Modifier.weight(1f),
                angle = angle,
            )
        }
    }
    FlipCard(flipped = true, front = {}, back = { SampleBack {} }, angle = 140f)
    ParticleKind.entries.forEach { kind ->
        Row(Modifier.fillMaxWidth()) {
            listOf(0.15f, 0.4f, 0.8f).forEach { frame ->
                Box(Modifier.weight(1f).height(190.dp)) { ParticleBurst(kind, 1, frame = frame) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GamesResults() {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        SyncRing(11, 16, "of 16", faces, "In sync on 11 of 16")
    }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        LearnedCard("Little Things", "Deniz would be out exploring by noon", icon = optionIcon("compass"))
        LearnedCard("Little Things", "Deniz is a toaster: warm and simple", index = 1, icon = optionIcon("sandwich"))
    }
    AreaSyncBar("Love map", "5 of 7", 5, 7, GameType.KnowMe.color)
    AreaSyncBar("Everyday life", "2 of 4", 2, 4, GameType.KnowMe.color, index = 1)
    DebateRow("Talk it out now", "Sleep on it first", optionIcon("messages-square"), optionIcon("moon"), faces)
    DebateRow("Mountains", "Sea", optionIcon("mountain"), optionIcon("waves"), faces, index = 1)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SharedChip("Voice notes", optionIcon("mic"))
        SharedChip("A pillow fort", optionIcon("castle"), index = 1)
        SharedChip("Sunset", optionIcon("sunset"), index = 2, accent = FloveTheme.colors.amber)
    }
    MiniStrip(listOf(true, true, false, true, true, false, true, true), GameType.KnowMe.color)
    Text("Icons for answers", style = FloveTheme.type.small, color = FloveTheme.colors.text2)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        com.hypergrapher.flove.core.designsystem.OptionIcons.names.forEach {
            androidx.compose.material3.Icon(optionIcon(it), it, Modifier.size(20.dp), tint = FloveTheme.colors.text2)
        }
    }
}

/** The pieces of the type page, the intro and history. */
@Composable
private fun GamesPages() {
    var live by remember { mutableStateOf(true) }
    var level by remember { mutableIntStateOf(2) }
    GameHero(
        GameType.KnowMe,
        "Know Me",
        "Little Things",
        "Everyday habits, comfort and funny self-knowledge",
        listOf(HeroPill(optionIcon("clock"), "5 min"), HeroPill(optionIcon("gift"), "Free")),
    )
    StepList(
        listOf(
            GameStep(optionIcon("pencil"), "Answer for you", "Pick what is true for you."),
            GameStep(optionIcon("sparkles"), "Guess Deniz", "The card flips."),
        ),
        GameType.KnowMe.color,
    )
    KindNote(AnnotatedString("No winner. Your score is shared."), optionIcon("heart-handshake"))
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val tile = Modifier.weight(1f).fillMaxHeight()
        val color = GameType.KnowMe.color
        ModeCard(optionIcon("clock"), "In your own time", "Deniz plays later.", !live, color, { live = false }, tile)
        ModeCard(optionIcon("users"), "Together now", "Deniz is here.", live, color, { live = true }, tile, badge = { LiveDot() })
    }
    LevelRow(1, "Light", "Everyday and playful", level == 1, { level = 1 })
    LevelRow(2, "Personal", "Closer, still easy", level == 2, { level = 2 })
    PickHero(
        "Pick for tonight",
        "Two decks you haven't tried",
        listOf(
            PickOption("a", GameType.DeepTalk, "Go deeper", "Warm-up to Real", "15 min"),
            PickOption("b", GameType.ThisOrThat, "Quick laugh", "Tiny Debates", "3 min"),
        ),
        {},
    )
}

/** The pieces of the results and of a past round. */
@Composable
private fun GamesSummary() {
    var open by remember { mutableStateOf(true) }
    ResultHero(GameType.MostLikely, "Who's More Likely · Sweet and Silly", "You agree on 8 of 12", "And 1 “you both said ME” moment.", 0) {
        SyncRing(8, 12, "of 12 agreed", faces, "You agree on 8 of 12")
    }
    ResultHeading(optionIcon("heart"), "Your fond portrait", FloveTheme.colors.rose, note = "What you agree on", count = 8)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PlayedBox("You", "17 Dec, 21:10", { MyFace(faces, AvatarSize.Sm) }, Modifier.weight(1f))
        PlayedBox("Deniz", "18 Dec, 08:30", { PartnerFace(faces, AvatarSize.Sm) }, Modifier.weight(1f))
    }
    FoldCard("Your karaoke move?", optionIcon("heart"), FloveTheme.colors.rose, open, "Open", { open = !open }) {
        Text("What we both said", style = FloveTheme.type.small, color = FloveTheme.colors.text2)
    }
    QuoteCard("What's a dream you've stopped talking about?", "Some answers are better out loud.", FloveTheme.colors.rose) {
        FloveButton("Plan a call", {}, variant = FloveButtonVariant.Soft)
    }
    ExchangeCard("Closer", "Fondness", "What have you changed your mind about since we met?", 2) {
        AnswerBubble("That I'm bad at long phone calls.", "You", mine = true)
        AnswerBubble("That distance means drifting apart.", "Deniz", mine = false, index = 1)
    }
}
