package com.hypergrapher.flove.feature.devtools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.designsystem.AvatarTone
import com.hypergrapher.flove.core.designsystem.BigLoveButton
import com.hypergrapher.flove.core.designsystem.DateLeaf
import com.hypergrapher.flove.core.designsystem.DayDial
import com.hypergrapher.flove.core.designsystem.FaceSteps
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FlovePill
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.HeroPerson
import com.hypergrapher.flove.core.designsystem.HomeHero
import com.hypergrapher.flove.core.designsystem.ImagePlaceholder
import com.hypergrapher.flove.core.designsystem.JoinedFaces
import com.hypergrapher.flove.core.designsystem.PhotoStack
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.SceneArt
import com.hypergrapher.flove.core.designsystem.TimelineStop
import com.hypergrapher.flove.core.designsystem.color
import com.hypergrapher.flove.core.designsystem.heartWaves
import com.hypergrapher.flove.core.model.ActivityType

/** The drawn scenes and the parts Home, Memories and Us are made of (docs/plan/design-polish.md). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ScenesGallery() {
    HomeHero(
        greeting = "Good evening, Ada",
        number = 412,
        numberLabel = "days together",
        detail = "since October 30, 2025",
        faces = {
            JoinedFaces(
                HeroPerson("Ada", caption = "You"),
                HeroPerson("Deniz", here = true, mood = FloveIcons.Moon, caption = "Deniz is here"),
                heartDescription = "Thinking of Deniz",
                onHeart = {},
            )
        },
        pills = { FlovePill("18-day streak", icon = FloveIcons.Flame, iconTint = FloveTheme.colors.peach) },
        next = { FloveButton("Answer today's questions", {}, variant = FloveButtonVariant.Light) },
    )
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Scene.entries.forEach { SceneArt(it, size = 112.dp) }
        SceneArt(Scene.Jar, size = 112.dp, fill = 0.3f)
        SceneArt(Scene.Bell, size = 112.dp, phase = 0.04f)
        SceneArt(Scene.EnvelopeOpen, size = 112.dp, phase = 0.5f)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3)) {
        DayDial(start = 0, now = 920, size = 150.dp) { Text("12:00 AM", color = FloveTheme.colors.text) }
        DayDial(start = 360, now = 120, size = 150.dp) { Text("6:00 AM", color = FloveTheme.colors.text) }
    }
    FaceSteps("Ada", AvatarTone.Me, 2, 4)
    FaceSteps("Deniz", AvatarTone.Partner, 4, 4)
    Row(horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s5)) {
        DateLeaf("23", "Dec", ActivityType.Calendar.color)
        DateLeaf("3", "Jan", FloveTheme.colors.peach)
        BigLoveButton("Thinking of you", {}, Modifier.heartWaves(FloveTheme.colors.rose))
    }
    Column {
        TimelineStop(FloveTheme.colors.violet2) { StopCard("Rooftop dinner, finally", 5) }
        TimelineStop(FloveTheme.colors.rose, last = true) { StopCard("First trip to Kaş", 1) }
    }
}

@Composable
private fun StopCard(
    title: String,
    photos: Int,
) {
    FloveCard(Modifier.fillMaxWidth().padding(vertical = FloveTheme.spacing.s2), accent = FloveTheme.colors.violet2) {
        Row(horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s4)) {
            PhotoStack(photos, Modifier.size(FloveTheme.sizes.memoryPhoto)) { ImagePlaceholder() }
            Text(title, style = FloveTheme.type.cardTitle, color = FloveTheme.colors.text)
        }
    }
}
