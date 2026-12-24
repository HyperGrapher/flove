package com.hypergrapher.flove.feature.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.SceneArt
import com.hypergrapher.flove.core.designsystem.color
import com.hypergrapher.flove.core.model.ActivityType
import com.hypergrapher.flove.core.model.location.DistanceText
import com.hypergrapher.flove.core.model.location.SharingState

/** The card's state, fetched again whenever Home comes to the foreground. */
@Composable
internal fun rememberMapCard(viewModel: MapCardViewModel = hiltViewModel()): MapCardUi? {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.onStart() }
    return state
}

/** The door to the map, or to the Location page while one of us has not said yes. */
@Composable
internal fun MapCard(
    map: MapCardUi,
    partnerName: String,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    val scene = FloveTheme.sizes.sceneCard
    val (title, hint) = mapCardText(map, partnerName)
    FloveCard(
        modifier.fillMaxWidth(),
        onClick = onOpen,
        accent = ActivityType.Location.color,
        background = { Streets(Modifier.matchParentSize()) },
        scene = { SceneArt(Scene.Pins, size = scene) },
    ) {
        Column(
            Modifier.padding(end = scene + FloveTheme.spacing.s3),
            verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s1),
        ) {
            Text(
                stringResource(R.string.map_card_eyebrow).uppercase(),
                style = FloveTheme.type.eyebrow,
                color = ActivityType.Location.color,
            )
            Text(title, style = FloveTheme.type.heading, color = c.text)
            Text(hint, style = FloveTheme.type.small, color = c.text2)
        }
    }
}

/** Streets and a river behind the card, fading out under the text (`tools/art/map_card.js`). */
@Composable
private fun Streets(modifier: Modifier) {
    val card = FloveTheme.colors.card
    val shade = Brush.horizontalGradient(0f to card.copy(alpha = STREETS_SHADE), STREETS_CLEAR to card.copy(alpha = 0f))
    Image(
        painterResource(R.drawable.map_streets),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        alpha = STREETS_ALPHA,
        modifier = modifier,
    )
    Box(modifier.background(shade))
}

private const val STREETS_ALPHA = 0.8f
private const val STREETS_SHADE = 0.75f

/** Where the shade under the text has ended, from the start of the card. */
private const val STREETS_CLEAR = 0.7f

@Composable
private fun mapCardText(
    map: MapCardUi,
    partnerName: String,
): Pair<String, String> {
    val apart = map.apartM
    return when {
        !map.premium -> {
            stringResource(R.string.map_card_off) to stringResource(R.string.map_card_premium_hint)
        }

        map.sharing == SharingState.Both && apart != null -> {
            stringResource(R.string.map_card_apart, DistanceText.of(apart, LocalConfiguration.current.locales[0])) to
                stringResource(R.string.map_card_open_hint)
        }

        map.sharing == SharingState.Both -> {
            stringResource(R.string.map_card_both) to stringResource(R.string.map_card_open_hint)
        }

        map.sharing.bothSaidYes -> {
            stringResource(R.string.map_card_paused) to stringResource(R.string.map_card_open_hint)
        }

        map.sharing == SharingState.OnlyMe -> {
            stringResource(R.string.map_card_off) to stringResource(R.string.map_card_waiting_hint, partnerName)
        }

        map.sharing == SharingState.OnlyPartner -> {
            stringResource(R.string.map_card_off) to stringResource(R.string.map_card_asked_hint, partnerName)
        }

        else -> {
            stringResource(R.string.map_card_off) to stringResource(R.string.map_card_off_hint)
        }
    }
}
