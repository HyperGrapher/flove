package com.hypergrapher.flove.feature.rituals

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.HeartRow
import com.hypergrapher.flove.core.designsystem.LockedStrip
import com.hypergrapher.flove.core.designsystem.ratingWord
import com.hypergrapher.flove.core.designsystem.revealBlur
import com.hypergrapher.flove.core.designsystem.revealBlurSupported
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * The partner's rating (docs/design/04-screens.md, Tonight): blurred and locked until I rate, then revealed.
 * Their value is never drawn while it is locked: on API 30 and below a lock strip stands in for the blurred hearts.
 */
@Composable
fun PartnerRatingPanel(
    state: TonightUi,
    modifier: Modifier = Modifier,
) {
    val tonight = state.state ?: return
    val partner = state.partnerName
    val c = FloveTheme.colors
    val spacing = FloveTheme.spacing
    val revealed = tonight.revealed
    if (!tonight.partnerRated) {
        LockedStrip(text = stringResource(R.string.tonight_partner_waiting, partner), modifier = modifier)
        return
    }
    val ratedAt = tonight.partnerRatedAt?.let { TIME.format(it.atZone(ZoneId.systemDefault())) }.orEmpty()
    val partnerRating = tonight.partnerRating
    Column(
        modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(spacing.s2),
    ) {
        // While locked the server sends no partner rating, so the hearts are empty and the blur hides nothing real.
        if (revealed || revealBlurSupported()) {
            Column(
                Modifier.fillMaxWidth().revealBlur(locked = !revealed),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(spacing.s2),
            ) {
                HeartRow(rating = partnerRating?.rating ?: 0)
                if (partnerRating != null) {
                    ratingWord(partnerRating.rating)?.let { word ->
                        Text(stringResource(word), style = FloveTheme.type.small, color = c.text2)
                    }
                }
                partnerRating?.line?.takeIf { it.isNotBlank() }?.let { line ->
                    Text(line, style = FloveTheme.type.body, color = c.text, textAlign = TextAlign.Center)
                }
            }
        }
        if (revealed) {
            Text(
                stringResource(R.string.tonight_partner_revealed, partner),
                style = FloveTheme.type.caption,
                color = c.text3,
            )
        } else {
            LockedStrip(text = stringResource(R.string.tonight_partner_locked, partner, ratedAt))
        }
    }
}

private val TIME: DateTimeFormatter = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
