package com.hypergrapher.flove.feature.devtools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FlyingHearts
import com.hypergrapher.flove.core.designsystem.FlyingHeartsState
import com.hypergrapher.flove.core.designsystem.HeroPerson
import com.hypergrapher.flove.core.designsystem.ListenLink
import com.hypergrapher.flove.core.designsystem.ListenPair

/** The parts of "Listen together" (M21G): both of us joined by the song, in every state, and hearts to let fly. */
@Composable
internal fun ListenGallery() {
    val spacing = FloveTheme.spacing
    val flying = remember { FlyingHeartsState() }
    Box(Modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(spacing.s5),
        ) {
            ListenLink.entries.forEach { link ->
                Text(link.name, style = FloveTheme.type.caption, color = FloveTheme.colors.text2)
                ListenPair(HeroPerson("A", caption = "You"), HeroPerson("D", caption = "Deniz"), link)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.s3)) {
                FloveButton("My hearts", { flying.send(mine = true) }, variant = FloveButtonVariant.Violet)
                FloveButton("Their hearts", { flying.send(mine = false) }, variant = FloveButtonVariant.Soft)
            }
        }
        FlyingHearts(flying, Modifier.matchParentSize())
    }
}
