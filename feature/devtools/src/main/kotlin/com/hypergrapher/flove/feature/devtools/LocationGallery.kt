package com.hypergrapher.flove.feature.devtools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.designsystem.AvatarTone
import com.hypergrapher.flove.core.designsystem.ChoiceCard
import com.hypergrapher.flove.core.designsystem.ConsentAnswer
import com.hypergrapher.flove.core.designsystem.ConsentFaces
import com.hypergrapher.flove.core.designsystem.ConsentPerson
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.LiveDot
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.SceneArt
import com.hypergrapher.flove.core.designsystem.StepSlider
import com.hypergrapher.flove.core.map.FloveMap
import com.hypergrapher.flove.core.map.FloveMapState
import com.hypergrapher.flove.core.map.LocalMapSurface
import com.hypergrapher.flove.core.map.MapCircle
import com.hypergrapher.flove.core.map.MapContent
import com.hypergrapher.flove.core.map.MapFace
import com.hypergrapher.flove.core.map.MapPhoto
import com.hypergrapher.flove.core.map.MapPicker
import com.hypergrapher.flove.core.map.MapSketch
import com.hypergrapher.flove.core.model.location.GeoPoint

/** M20: the lock between the two of us, the parts of the location screens and the map. */
@Composable
internal fun LocationGallery() {
    Consent()
    var mode by remember { mutableIntStateOf(0) }
    var radius by remember { mutableIntStateOf(400) }
    ChoiceCard("While Flove is open", "Then your last spot stays, with its time.", mode == 0, { mode = 0 }, icon = FloveIcons.MapPinned)
    ChoiceCard("On my way only", "Share for one trip.", mode == 1, { mode = 1 }, icon = FloveIcons.Navigation)
    StepSlider(radius, { radius = it }, 100..1000, 50, "Radius", "$radius m")
    Row(horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s4)) {
        LiveDot(FloveTheme.colors.mint)
        LiveDot(FloveTheme.colors.amber, pulsing = false)
    }
    Maps(radius)
}

@Composable
private fun Consent() {
    var mine by remember { mutableStateOf(ConsentAnswer.Yes) }
    var theirs by remember { mutableStateOf(ConsentAnswer.Waiting) }
    FloveCard(Modifier.fillMaxWidth(), accent = FloveTheme.colors.sky) {
        ConsentFaces(
            ConsentPerson("You", mine, mine.name),
            ConsentPerson("Deniz", theirs, if (theirs == ConsentAnswer.Waiting) "Asked 2 h ago" else theirs.name),
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2)) {
        fun ConsentAnswer.next() = ConsentAnswer.entries[(ordinal + 1) % ConsentAnswer.entries.size]
        FloveButton("Me", { mine = mine.next() }, Modifier.weight(1f), FloveButtonVariant.Soft)
        FloveButton("Deniz", { theirs = theirs.next() }, Modifier.weight(1f), FloveButtonVariant.Soft)
        SceneArt(Scene.Pins, size = FloveTheme.sizes.sceneSmall)
    }
    FloveCard(Modifier.fillMaxWidth(), accent = FloveTheme.colors.mint) {
        ConsentFaces(
            ConsentPerson("You", ConsentAnswer.Yes, "Said yes"),
            ConsentPerson("Deniz", ConsentAnswer.Yes, "Said yes"),
        )
    }
    FloveCard(Modifier.fillMaxWidth()) {
        ConsentFaces(
            ConsentPerson("You", ConsentAnswer.Paused, "Paused"),
            ConsentPerson("Deniz", ConsentAnswer.Yes, "Said yes"),
        )
    }
}

@Composable
private fun Maps(radius: Int) {
    val work = GeoPoint(52.5208, 13.4094)
    val map = remember { FloveMapState(work, 14.0) }
    val picker = remember { FloveMapState(work, 14.0) }
    CompositionLocalProvider(LocalMapSurface provides { s, c, i, _, m -> MapSketch(s, c, i, m) }) {
        FloveMap(
            map,
            Modifier.fillMaxWidth().height(330.dp),
            MapContent(
                listOf(
                    MapFace("me", "Ada", AvatarTone.Me, GeoPoint(52.5163, 13.3977), live = true),
                    MapFace("partner", "Deniz", AvatarTone.Partner, work, label = "2 min ago"),
                ),
                listOf(MapCircle("work", "Deniz's work", FloveIcons.Briefcase, work, 160)),
            ),
        )
        Row(Modifier.padding(top = FloveTheme.spacing.s2), Arrangement.spacedBy(FloveTheme.spacing.s2)) {
            MapPicker(picker, FloveIcons.House, Modifier.weight(1f).height(200.dp), radiusM = radius)
            FloveMap(
                map,
                Modifier.weight(1f).height(200.dp),
                MapContent(photos = listOf(MapPhoto("m", "Rooftop", work, count = 3))),
            )
        }
    }
}
