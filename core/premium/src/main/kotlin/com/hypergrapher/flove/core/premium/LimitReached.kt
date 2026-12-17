package com.hypergrapher.flove.core.premium

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.designsystem.FloveBottomSheet
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FlovePill
import com.hypergrapher.flove.core.designsystem.FlovePillTone
import com.hypergrapher.flove.core.designsystem.FloveTheme

/** The free limits the server reports as `LIMIT_REACHED:<kind>` (docs/design/07-premium.md 4). */
enum class LimitKind(
    val wire: String,
    val feature: PremiumFeature,
    @StringRes val title: Int,
    @StringRes val body: Int,
) {
    Appreciations(
        "appreciations",
        PremiumFeature.Appreciations,
        R.string.limit_appreciations_title,
        R.string.limit_appreciations_body,
    ),
    SealedLetters("sealed_letters", PremiumFeature.Letters, R.string.limit_letters_title, R.string.limit_letters_body),
    Photos("photos", PremiumFeature.Photos, R.string.limit_photos_title, R.string.limit_photos_body),

    /** A limit this app version does not know yet: the general text, still with a way to Premium. */
    Other("other", PremiumFeature.QuestionPacks, R.string.limit_other_title, R.string.limit_other_body),
    ;

    companion object {
        fun from(error: FloveError.LimitReached): LimitKind = entries.firstOrNull { it.wire == error.kind } ?: Other
    }
}

/** What a failed action should show for [error]: the limit sheet for a limit, null for anything else. */
fun FloveError.limitKindOrNull(): LimitKind? = (this as? FloveError.LimitReached)?.let(LimitKind::from)

/** Friendly sheet: what the limit is, "Premium removes it", and "Not now". */
@Composable
fun LimitReachedSheet(
    kind: LimitKind,
    onSeePremium: (PremiumFeature) -> Unit,
    onDismiss: () -> Unit,
) {
    FloveBottomSheet(onDismiss = onDismiss) {
        LimitReachedBody(kind, onSeePremium = { onSeePremium(kind.feature) }, onDismiss = onDismiss)
    }
}

/** The sheet's content; screenshot tests draw it without the dialog window. */
@Composable
fun LimitReachedBody(
    kind: LimitKind,
    onSeePremium: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
    ) {
        FlovePill(text = stringResource(R.string.premium_pill), tone = FlovePillTone.Premium, icon = FloveIcons.Crown)
        Text(
            stringResource(kind.title),
            style = FloveTheme.type.title,
            color = FloveTheme.colors.text,
            textAlign = TextAlign.Center,
        )
        Text(
            stringResource(kind.body),
            style = FloveTheme.type.body,
            color = FloveTheme.colors.text2,
            textAlign = TextAlign.Center,
        )
        FloveButton(
            text = stringResource(R.string.limit_see_premium),
            onClick = onSeePremium,
            modifier = Modifier.fillMaxWidth(),
            variant = FloveButtonVariant.Premium,
        )
        FloveButton(
            text = stringResource(R.string.limit_not_now),
            onClick = onDismiss,
            modifier = Modifier.fillMaxWidth(),
            variant = FloveButtonVariant.Ghost,
        )
    }
}
