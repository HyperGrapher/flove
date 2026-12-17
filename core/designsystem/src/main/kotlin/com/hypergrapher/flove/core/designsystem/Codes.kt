package com.hypergrapher.flove.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

private const val CODE_LENGTH = 6

/** A code shown in big letter tiles (your invite code); [large] fills the width on normal phones. */
@Composable
fun CodeTiles(
    code: String,
    modifier: Modifier = Modifier,
    length: Int = CODE_LENGTH,
) {
    val c = FloveTheme.colors
    val shape = RoundedCornerShape(FloveTheme.radii.lg)
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2)) {
        repeat(length) { index ->
            Box(
                Modifier
                    .size(48.dp, 64.dp)
                    .background(c.card, shape)
                    .border(1.dp, c.line2, shape),
                contentAlignment = Alignment.Center,
            ) {
                Text(code.getOrNull(index)?.toString().orEmpty(), style = FloveTheme.type.numberSmall, color = c.text)
            }
        }
    }
}

/**
 * Letter tiles that take typing and pasting. The caller decides which characters count (see `InviteCodes.normalize`);
 * the field only asks for capital letters and turns suggestions off.
 */
@Composable
fun CodeField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    length: Int = CODE_LENGTH,
    error: Boolean = false,
    enabled: Boolean = true,
) {
    val c = FloveTheme.colors
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    BasicTextField(
        value = value,
        onValueChange = { onValueChange(it.take(length * 2)) },
        enabled = enabled,
        interactionSource = interaction,
        singleLine = true,
        keyboardOptions =
            KeyboardOptions(
                capitalization = KeyboardCapitalization.Characters,
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Ascii,
            ),
        textStyle = FloveTheme.type.title.copy(color = c.text, textAlign = TextAlign.Center),
        cursorBrush = SolidColor(c.violet2),
        modifier = modifier.focusRequester(focusRequester),
        decorationBox = { inner ->
            // The real field is invisible; it still receives focus, the keyboard and pasted text.
            Box {
                Box(Modifier.size(1.dp)) { inner() }
                Row(
                    modifier =
                        Modifier.clickable(
                            enabled = enabled,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            focusRequester.requestFocus()
                            keyboard?.show()
                        },
                    horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
                ) {
                    repeat(length) { index ->
                        val active = focused && index == value.length.coerceAtMost(length - 1)
                        val shape = RoundedCornerShape(FloveTheme.radii.md)
                        val boxDescription = stringResource(R.string.code_box, index + 1, length)
                        Box(
                            modifier =
                                Modifier
                                    .size(48.dp, 56.dp)
                                    .background(c.bg2, shape)
                                    .border(1.dp, inputBorderColor(active, error), shape)
                                    .semantics { contentDescription = boxDescription },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = value.getOrNull(index)?.toString().orEmpty(),
                                style = FloveTheme.type.title,
                                color = c.text,
                            )
                        }
                    }
                }
            }
        },
    )
}
