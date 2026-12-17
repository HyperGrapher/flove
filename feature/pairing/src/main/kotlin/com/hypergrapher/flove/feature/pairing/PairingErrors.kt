package com.hypergrapher.flove.feature.pairing

import androidx.annotation.StringRes
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.designsystem.R as DesignR

/** The friendly text for an error on the pairing screen (English and German in the resources). */
@StringRes
fun FloveError.pairingMessage(): Int =
    when (this) {
        FloveError.InviteInvalid -> R.string.pairing_error_invalid
        FloveError.InviteExpired -> R.string.pairing_error_expired
        FloveError.InviteUsed -> R.string.pairing_error_used
        FloveError.OwnInvite -> R.string.pairing_error_own
        FloveError.AlreadyPaired -> R.string.pairing_error_already_paired
        FloveError.TooManyRequests -> R.string.pairing_error_too_many
        FloveError.Network -> DesignR.string.error_network
        else -> DesignR.string.error_generic
    }
