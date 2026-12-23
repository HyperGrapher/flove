package com.hypergrapher.flove.feature.devtools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.SceneArt
import com.hypergrapher.flove.core.designsystem.games.AnsweredFaces
import com.hypergrapher.flove.core.designsystem.games.BeyondLook
import com.hypergrapher.flove.core.designsystem.games.BeyondTile
import com.hypergrapher.flove.core.designsystem.games.BreathingCircle
import com.hypergrapher.flove.core.designsystem.games.BucketHero
import com.hypergrapher.flove.core.designsystem.games.BucketRow
import com.hypergrapher.flove.core.designsystem.games.CheckInCard
import com.hypergrapher.flove.core.designsystem.games.CheckInQuestionCard
import com.hypergrapher.flove.core.designsystem.games.Consent
import com.hypergrapher.flove.core.designsystem.games.CoupleFaces
import com.hypergrapher.flove.core.designsystem.games.FillingCup
import com.hypergrapher.flove.core.designsystem.games.GuideStep
import com.hypergrapher.flove.core.designsystem.games.HeartsSideBySide
import com.hypergrapher.flove.core.designsystem.games.IdeaLook
import com.hypergrapher.flove.core.designsystem.games.IdeaSwiper
import com.hypergrapher.flove.core.designsystem.games.MatchMoment
import com.hypergrapher.flove.core.designsystem.games.MatchRow
import com.hypergrapher.flove.core.designsystem.games.TopWay
import com.hypergrapher.flove.core.designsystem.games.WayRating
import com.hypergrapher.flove.core.designsystem.games.WordsSideBySide
import com.hypergrapher.flove.core.designsystem.icon
import com.hypergrapher.flove.core.designsystem.optionIcon
import com.hypergrapher.flove.core.ui.games.partner
import java.util.Date
import kotlin.collections.List

// The gallery of Explore's extras (M16).

private val couple = CoupleFaces("B", "D")

@Composable
internal fun ExtrasDoors() {
    val c = FloveTheme.colors
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        listOf(Scene.Cup, Scene.Picnic, Scene.Checklist, Scene.Lifebuoy).forEach { SceneArt(it, size = 80.dp, phase = 0.5f) }
    }
    CheckInCard("This week", "How was our week?", "Six short questions, then side by side.", {}) {
        AnsweredFaces(couple, mine = false, partner = true, description = "Deniz has answered")
    }
    val looks =
        listOf(
            BeyondLook("What fills your cup", "You both took it in November. Again?", Scene.Cup, c.rose, "cup"),
            BeyondLook("Date ideas", "20 new ideas to swipe", Scene.Picnic, c.amber, "date-ideas", badge = "3 matches"),
            BeyondLook("Our bucket list", "14 ideas, 5 done", Scene.Checklist, c.mint, "bucket-list"),
            BeyondLook("Had a rough moment?", "A calm guide in five steps", Scene.Lifebuoy, c.indigo, "repair"),
        )
    looks.chunked(2).forEach { pair ->
        Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            pair.forEach { BeyondTile(it, {}, Modifier.weight(1f).fillMaxHeight()) }
        }
    }
}

private val idea =
    IdeaLook(
        "Cook the same recipe on a call",
        "Same dish, two kitchens. Eat together at the end.",
        optionIcon("chef-hat"),
        listOf("Apart", "At home", "1 h"),
        2,
    )

@Composable
internal fun ExtrasDates() {
    IdeaSwiper(idea, {}, { mapOf(Consent.No to "Not for us", Consent.Maybe to "Maybe", Consent.Yes to "Yes").getValue(it) })
    MatchRow(idea.copy(title = "Ferry to the islands", icon = optionIcon("waves"), hue = 3), "You both said yes") {
        FloveButton("Plan it", {}, variant = FloveButtonVariant.Soft, size = FloveButtonSize.Small)
    }
    Box(Modifier.height(420.dp)) {
        MatchMoment("It's a match", "You both want to cook the same recipe on a call.", couple, frame = 0.4f) {
            FloveButton("Plan it", {})
            FloveButton("Keep swiping", {}, variant = FloveButtonVariant.Ghost)
        }
    }
}

@Composable
internal fun ExtrasCup() {
    var value by remember { mutableStateOf<Int?>(4) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
            FillingCup(0.78f, mine = true, description = "Your cup")
            listOf("Time together", "Kind words", "Support for my goals").forEachIndexed { i, way -> TopWay(i + 1, way, true) }
        }
        Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
            FillingCup(0.6f, mine = false, description = "Deniz's cup")
            listOf("Little surprises", "Time together", "Touch, or a voice close by").forEachIndexed { i, way ->
                TopWay(i + 1, way, false)
            }
        }
    }
    WayRating(optionIcon("clock"), "Time together", "Undivided attention, near or far", value, { value = it }, { "$it of 5" })
    WayRating(optionIcon("gift"), "Little surprises", "Small things that say “I thought of you”", null, {}, { "$it of 5" })
    WayRating(optionIcon("laugh"), "Play and laughter", "Being silly together", 0, {}, { "$it of 5" })
}

@Composable
internal fun ExtrasBucket() {
    var done by remember { mutableStateOf(false) }
    BucketHero("Together so far", "5 of 14 done", 5, 14, "36%")
    BucketRow("Learn ten words of each other's language", "Added by you · Dec 10", done, { done = !done }, "Done", source = "Wish List", onDelete = {})
    BucketRow("Watch the same sunset from where we each are", "Done by Deniz · Dec 12", true, {}, "Done", source = "Date ideas")
    BucketRow("See the northern lights", "Added by Deniz · Nov 2", false, {}, "Done")
}

@Composable
internal fun ExtrasCalm() {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        listOf(0.02f, 0.25f, 0.5f).forEach { BreathingCircle("Breathe in", "Breathe out", "Breathe slowly", size = 118.dp, phase = it) }
    }
    BreathingCircle("Breathe in", "Breathe out", "Breathe slowly", phase = 0.4f)
    GuideStep(
        "Step 1 of 5 · Pause",
        FloveIcons.CirclePause,
        "Take 20 minutes apart",
        "A racing heart makes it hard to hear each other. Step away kindly, and say when you'll be back.",
        "Words that help",
        "“I want to get this right. Can we pause and talk at half past nine?”",
    )
    CheckInQuestionCard("Connection", "How connected did you feel this week?") {
        HeartsSideBySide(4, 5, "You", "Deniz", couple) { name, value -> "$name: $value of 5" }
    }
    CheckInQuestionCard("Fondness", "A moment you'd like to keep") {
        WordsSideBySide("The voice note on Wednesday morning.", "Falling asleep laughing on Friday's call.", "You", "Deniz", "No answer")
    }
}
