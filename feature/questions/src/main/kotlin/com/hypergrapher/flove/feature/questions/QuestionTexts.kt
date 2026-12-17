package com.hypergrapher.flove.feature.questions

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.model.QuestionKind
import com.hypergrapher.flove.core.designsystem.R as DesignR

@Composable
internal fun kindLabel(kind: QuestionKind): String =
    stringResource(
        when (kind) {
            QuestionKind.Guess -> R.string.question_kind_guess
            QuestionKind.PickOne -> R.string.question_kind_pick_one
            QuestionKind.YesNo -> R.string.question_kind_yes_no
            QuestionKind.Write -> R.string.question_kind_write
        },
    )

/** The message under a card or the thread input when the server refused something. */
@Composable
internal fun questionErrorText(
    error: FloveError,
    partnerName: String,
): String =
    when (error) {
        FloveError.AlreadyAnswered -> stringResource(R.string.question_error_locked, partnerName)
        FloveError.Expired -> stringResource(R.string.question_error_expired)
        FloveError.Network -> stringResource(DesignR.string.error_network)
        else -> stringResource(DesignR.string.error_generic)
    }
