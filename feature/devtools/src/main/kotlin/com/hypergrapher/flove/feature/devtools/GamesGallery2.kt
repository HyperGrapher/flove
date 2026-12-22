package com.hypergrapher.flove.feature.devtools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.games.color
import com.hypergrapher.flove.core.designsystem.games.AreaPicker
import com.hypergrapher.flove.core.designsystem.games.AreaRater
import com.hypergrapher.flove.core.designsystem.games.ChartCard
import com.hypergrapher.flove.core.designsystem.games.ChartPoint
import com.hypergrapher.flove.core.designsystem.games.Consent
import com.hypergrapher.flove.core.designsystem.games.ConsentSwiper
import com.hypergrapher.flove.core.designsystem.games.CoupleFaces
import com.hypergrapher.flove.core.designsystem.games.DotLine
import com.hypergrapher.flove.core.designsystem.games.DotMap
import com.hypergrapher.flove.core.designsystem.games.ExperimentCard
import com.hypergrapher.flove.core.designsystem.games.GameOption
import com.hypergrapher.flove.core.designsystem.games.LaterCard
import com.hypergrapher.flove.core.designsystem.games.LineSlider
import com.hypergrapher.flove.core.designsystem.games.LoveMapCard
import com.hypergrapher.flove.core.designsystem.games.LoveMapChart
import com.hypergrapher.flove.core.designsystem.games.LoveMapPetal
import com.hypergrapher.flove.core.designsystem.games.RankCompare
import com.hypergrapher.flove.core.designsystem.games.RankTopThree
import com.hypergrapher.flove.core.designsystem.games.SharedLine
import com.hypergrapher.flove.core.designsystem.games.SharedWish
import com.hypergrapher.flove.core.designsystem.games.TrendChart
import com.hypergrapher.flove.core.designsystem.games.TypeBars
import com.hypergrapher.flove.core.designsystem.games.TypeCount
import com.hypergrapher.flove.core.designsystem.games.WeekDot
import com.hypergrapher.flove.core.designsystem.games.WishField
import com.hypergrapher.flove.core.designsystem.optionIcon
import com.hypergrapher.flove.core.model.games.GameType

private val couple = CoupleFaces("B", "D")

private fun option(
    key: String,
    text: String,
    icon: String,
) = GameOption(key, text, optionIcon(icon))

private val adventures =
    listOf(
        option("new_city", "A city we don't know", "building-2"),
        option("no_signal", "Nature with no signal", "trees"),
        option("festival", "A festival", "ticket"),
        option("skill", "A skill we learn together", "graduation-cap"),
        option("roots", "Where one of us grew up", "house"),
    )

/** Same Page: the line, both dots on it, the map of a round and the top threes. */
@Composable
internal fun GamesSamePage() {
    var step by remember { mutableStateOf<Int?>(null) }
    var picked by remember { mutableStateOf(listOf("no_signal", "roots")) }
    val names: (Int) -> String = { listOf("Fully the left end", "More left", "Right in the middle", "More right", "Fully the right end")[it - 1] }
    LineSlider(step, { step = it }, "Memories now", "Save for later", "Drag the dot to where you are", "Where you are", names)
    LineSlider(4, {}, "Memories now", "Save for later", "", "Where you are", names)
    RankTopThree(
        adventures,
        picked,
        { key -> picked = if (key in picked) picked - key else picked + key },
        GameType.SamePage.color,
        { "Place $it" },
    )
    DotLine(SharedLine("Visits", 2, 4, "Every few weeks", "Every few months"), couple)
    DotLine(SharedLine("Home", 4, 4, "Always plugged in", "As offline as possible"), couple)
    DotMap(
        listOf(
            SharedLine("Memories or saving", 3, 2),
            SharedLine("How often to visit", 5, 2),
            SharedLine("Home in five years", 4, 4),
        ),
    )
    RankCompare(adventures.take(3), listOf(adventures[1], adventures[0], adventures[4]), "You", "Deniz", couple)
    listOf(0.2f, 0.5f, 0.8f).forEach { DotLine(SharedLine("", 2, 5, "Dots land", "$it"), couple, progress = it) }
}

@Composable
internal fun GamesWishes() {
    val mint = GameType.WishList.color
    var wish by remember { mutableIntStateOf(0) }
    val texts = listOf("A phones-down hour together every week", "Learning ten words of each other's language")
    ConsentSwiper(
        texts[wish % 2],
        "Affection",
        optionIcon(if (wish % 2 == 0) "smartphone" else "languages"),
        Consent.Yes,
        { wish++ },
        { listOf("Not for me", "Maybe", "Yes")[it.ordinal] },
        mint,
        enterKey = wish,
    )
    SharedWish(texts[0], optionIcon("smartphone"), couple, mint)
    SharedWish(texts[1], optionIcon("languages"), couple, mint, index = 1, note = "Since December") {
        FloveButton("Plan it", {}, variant = FloveButtonVariant.Soft, size = FloveButtonSize.Small, leadingIcon = optionIcon("calendar-heart"))
    }
}

@Composable
internal fun GamesGrow() {
    val peach = GameType.GrowTogether.color
    var rating by remember { mutableStateOf<Int?>(null) }
    var area by remember { mutableStateOf<String?>("time") }
    var text by remember { mutableStateOf("kept Thursday evenings just for us") }
    val labels = listOf("Thriving", "Good", "Could grow", "Wish we had more")
    AreaRater("Laughing together", optionIcon("laugh"), 1, {}, labels, peach)
    AreaRater("Feeling heard", optionIcon("ear"), rating, { rating = it }, labels, peach, index = 1)
    AreaPicker(
        listOf(
            option("time", "Time just for us", "hourglass"),
            option("new", "Trying new things", "rocket"),
            option("argue", "Handling disagreements", "messages-square"),
        ),
        area,
        { area = it },
        peach,
    )
    WishField(text, { text = it }, "I'd love it if we…", "kept one evening a week just for us", 200)
    ExperimentCard(
        "Time just for us",
        optionIcon("hourglass"),
        "One evening a week with no plans except each other",
        "Until December 29",
        listOf("M", "T", "W", "T", "F", "S", "S").mapIndexed { i, d -> WeekDot(d, today = i == 3, past = i < 3) },
        "Day 4 of 7",
        peach,
    ) {
        Text("Did we try it this week?", style = FloveTheme.type.label, color = FloveTheme.colors.text)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FloveButton("Yes, we did", {}, variant = FloveButtonVariant.Soft, size = FloveButtonSize.Small)
            FloveButton("Not yet", {}, variant = FloveButtonVariant.Tonal, size = FloveButtonSize.Small)
        }
    }
}

private val petals =
    listOf(
        Triple("Love map", 0.9f, 0.7f),
        Triple("Fondness", 0.7f, 0.5f),
        Triple("Support", 0.8f, 0.9f),
        Triple("Communication", 0.4f, 0.3f),
        Triple("Conflict and repair", 0.25f, null),
        Triple("Fun and play", 1f, 0.8f),
        Triple("Novelty", 0.5f, 0.4f),
        Triple("Affection", 0.45f, 0.5f),
        Triple("Trust", 0.3f, 0f),
        Triple("Shared dreams", 0.55f, null),
        Triple("Everyday life", 0.8f, 0.6f),
        Triple("Family and friends", 0.35f, 0.5f),
        Triple("Distance", 0f, null),
    ).map { (name, explored, sync) -> LoveMapPetal(name, explored, sync, "$name: a tap tells the numbers") }

@Composable
internal fun GamesLearned() {
    LoveMapCard("Your love map", "You know each other best at play and support", "How much you've explored", "Guesses in sync") {
        LoveMapChart(petals, "", "Tap a petal to read it")
    }
    ChartCard("Rounds by type", "12 finished together") {
        TypeBars(GameType.entries.mapIndexed { i, type -> TypeCount(type, typeNames[i], listOf(5, 2, 1, 2, 1, 0, 1)[i]) })
    }
    ChartCard("Know Me, over time", "Your shared score, round by round") {
        TrendChart(
            listOf(0.44f, 0.5f, 0.6f, 0.56f, 0.69f).mapIndexed { i, v -> ChartPoint(v, "Round ${i + 1}: ${(v * 16).toInt()} of 16") },
            "",
            "All",
            "Half",
            "None",
            "Oct 20",
            "Dec 18",
        )
    }
    LaterCard("Gentle insights from your answers", "Turns on only when you both say yes.", optionIcon("brain"), "Later")
}

private val typeNames =
    listOf("Know Me", "This or That", "Who's More Likely", "Deep Talk Ladder", "Same Page", "Wish List", "Grow Together")
