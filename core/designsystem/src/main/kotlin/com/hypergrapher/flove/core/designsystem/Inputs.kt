package com.hypergrapher.flove.core.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

private const val RING_ALPHA = 0.18f
private const val TEXT_AREA_MAX_LINES = 6

@Composable
internal fun inputBorderColor(
    focused: Boolean,
    error: Boolean,
) = when {
    error -> FloveTheme.colors.error
    focused -> FloveTheme.colors.violet
    else -> FloveTheme.colors.line2
}

/** Draws the 4 dp violet ring that surrounds a focused input. */
@Composable
private fun Modifier.focusRing(
    focused: Boolean,
    error: Boolean,
): Modifier {
    val color = (if (error) FloveTheme.colors.error else FloveTheme.colors.violet).copy(alpha = RING_ALPHA)
    val radius = FloveTheme.radii.lg
    return if (!focused) {
        this
    } else {
        drawBehind {
            val r = radius.toPx()
            val w = 4.dp.toPx()
            drawRoundRect(
                color = color,
                topLeft = Offset(-w / 2, -w / 2),
                size = Size(size.width + w, size.height + w),
                cornerRadius = CornerRadius(r + w / 2),
                style = Stroke(w),
            )
        }
    }
}

@Composable
private fun FieldLabel(text: String) {
    Text(
        text = text,
        style = FloveTheme.type.small.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold),
        color = FloveTheme.colors.text2,
        modifier = Modifier.padding(bottom = FloveTheme.spacing.s2),
    )
}

@Composable
private fun FieldError(text: String) {
    Text(
        text,
        style = FloveTheme.type.small,
        color = FloveTheme.colors.error,
        modifier = Modifier.padding(top = FloveTheme.spacing.s2),
    )
}

/** Single-line field: 54 dp, `bg2` fill, `line2` border, label above, violet focus ring, error message below. */
@Composable
fun FloveTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    error: String? = null,
    password: Boolean = false,
    enabled: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    contentType: ContentType? = null,
    /** One line by default; a long value (a letter's title) wraps when this is false. */
    singleLine: Boolean = true,
) {
    val c = FloveTheme.colors
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    var visible by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(FloveTheme.radii.lg)
    Column(modifier) {
        FieldLabel(label)
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = singleLine,
            interactionSource = interaction,
            textStyle = FloveTheme.type.body.copy(color = c.text),
            cursorBrush = SolidColor(c.violet2),
            keyboardOptions =
                if (password) {
                    keyboardOptions.copy(
                        keyboardType = KeyboardType.Password,
                    )
                } else {
                    keyboardOptions
                },
            visualTransformation =
                if (password &&
                    !visible
                ) {
                    PasswordVisualTransformation()
                } else {
                    VisualTransformation.None
                },
            keyboardActions = keyboardActions,
            modifier =
                Modifier.fillMaxWidth().then(
                    // Autofill hint so password managers fill the right field.
                    if (contentType != null) Modifier.semantics { this.contentType = contentType } else Modifier,
                ),
            decorationBox = { inner ->
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .focusRing(focused, error != null)
                            .background(c.bg2, shape)
                            .border(1.dp, inputBorderColor(focused, error != null), shape)
                            .padding(horizontal = FloveTheme.spacing.s4),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(1f)) {
                        if (value.isEmpty()) Text(placeholder, style = FloveTheme.type.body, color = c.text3)
                        inner()
                    }
                    if (password) {
                        Icon(
                            imageVector = if (visible) FloveIcons.EyeOff else FloveIcons.Eye,
                            contentDescription =
                                stringResource(
                                    if (visible) R.string.cd_hide_password else R.string.cd_show_password,
                                ),
                            tint = c.text3,
                            modifier =
                                Modifier
                                    .size(24.dp)
                                    .clickable(role = Role.Button) { visible = !visible },
                        )
                    }
                }
            },
        )
        if (error != null) FieldError(error)
    }
}

/** Multi-line field: at least 110 dp, grows to six lines, counter at the bottom right when [maxLength] is set. */
@Composable
fun FloveTextArea(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    maxLength: Int? = null,
    error: String? = null,
) {
    val c = FloveTheme.colors
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val shape = RoundedCornerShape(FloveTheme.radii.lg)
    Column(modifier) {
        FieldLabel(label)
        BasicTextField(
            value = value,
            onValueChange = { if (maxLength == null || it.length <= maxLength) onValueChange(it) },
            interactionSource = interaction,
            maxLines = TEXT_AREA_MAX_LINES,
            textStyle = FloveTheme.type.body.copy(color = c.text),
            cursorBrush = SolidColor(c.violet2),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .focusRing(focused, error != null)
                            .background(c.bg2, shape)
                            .border(1.dp, inputBorderColor(focused, error != null), shape)
                            .padding(FloveTheme.spacing.s4),
                ) {
                    Box(Modifier.defaultMinSize(minHeight = 78.dp)) {
                        if (value.isEmpty()) Text(placeholder, style = FloveTheme.type.body, color = c.text3)
                        inner()
                    }
                    if (maxLength != null) {
                        Text(
                            text = stringResource(R.string.char_counter, value.length, maxLength),
                            style = FloveTheme.type.caption,
                            color = if (value.length >= maxLength) c.amber else c.text3,
                            textAlign = TextAlign.End,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            },
        )
        if (error != null) FieldError(error)
    }
}

/**
 * Six-digit code field. One hidden text field drives six 48 x 56 dp boxes, so pasting "123456" fills them all
 * and typing advances automatically.
 */
@Composable
fun OtpField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    length: Int = OTP_LENGTH,
    error: Boolean = false,
) {
    val c = FloveTheme.colors
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    BasicTextField(
        value = value,
        onValueChange = { onValueChange(it.filter(Char::isDigit).take(length)) },
        interactionSource = interaction,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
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
                        val boxDescription = stringResource(R.string.otp_box, index + 1, length)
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

const val OTP_LENGTH = 6

private const val FIELD_GLOW = 0.22f

/** A search field: the magnifier in front, a cross that empties it, and a soft ring while it has the focus. */
@Composable
fun FloveSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    clearLabel: String,
    modifier: Modifier = Modifier,
    onSearch: () -> Unit = {},
) {
    val c = FloveTheme.colors
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val shape = RoundedCornerShape(FloveTheme.radii.xl)
    val ring by animateColorAsState(
        if (focused) c.violet.copy(alpha = FIELD_GLOW) else Color.Transparent,
        label = "ring",
    )
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        interactionSource = interaction,
        textStyle = FloveTheme.type.body.copy(color = c.text),
        cursorBrush = SolidColor(c.violet2),
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSearch() }),
        modifier = modifier.semantics { contentDescription = placeholder },
    ) { field ->
        Row(
            Modifier
                .border(4.dp, ring, RoundedCornerShape(FloveTheme.radii.xl + 4.dp))
                .padding(4.dp)
                .clip(shape)
                .background(c.card)
                .border(1.dp, if (focused) c.violet2 else c.line2, shape)
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .padding(start = FloveTheme.spacing.s4, end = FloveTheme.spacing.s1),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
        ) {
            Icon(FloveIcons.Search, null, Modifier.size(20.dp), tint = if (focused) c.violet2 else c.text2)
            Box(Modifier.weight(1f)) {
                if (value.isEmpty()) {
                    Text(
                        placeholder,
                        style = FloveTheme.type.body,
                        color = c.text3,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                field()
            }
            if (value.isNotEmpty()) FloveIconButton(FloveIcons.X, clearLabel, { onValueChange("") }, tint = c.text2)
        }
    }
}
