package com.hypergrapher.flove.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

/** One day of the streak strip: a warm day that counts, a frozen day, a missed day, or today while it is still open. */
enum class StreakDayState { Done, Frozen, Missed, Today }

/** One square of [StreakWeek]: the day's letter (from the locale) and its state. */
data class StreakWeekDay(
    val label: String,
    val state: StreakDayState,
)

/**
 * The seven days of the shared streak (14-us.html `.week`): 26 dp squares with the day letter under each. Done days
 * are the warm gradient with a check, frozen days are sky-blue, missed days are faint, and today is a dashed peach
 * outline until it counts.
 */
@Composable
fun StreakWeek(
    days: List<StreakWeekDay>,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
    ) {
        days.forEach { day ->
            Column(
                Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s1),
            ) {
                StreakSquare(day.state)
                Text(
                    day.label,
                    style = FloveTheme.type.tabLabel,
                    color = FloveTheme.colors.text3,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun StreakSquare(state: StreakDayState) {
    val c = FloveTheme.colors
    val shape = RoundedCornerShape(FloveTheme.radii.sm)
    val side = Modifier.size(SquareSize)
    when (state) {
        StreakDayState.Done -> {
            Box(
                side.clip(shape).background(FloveBrushes.warm),
                contentAlignment = Alignment.Center,
            ) {
                Icon(FloveIcons.Check, contentDescription = null, Modifier.size(CheckSize), tint = c.onAccent)
            }
        }

        StreakDayState.Frozen -> {
            Box(
                side
                    .clip(shape)
                    .background(c.sky.copy(alpha = FROZEN_FILL_ALPHA))
                    .border(1.dp, c.sky.copy(alpha = FROZEN_BORDER_ALPHA), shape),
            )
        }

        StreakDayState.Missed -> {
            Box(side.clip(shape).background(c.fillFaint))
        }

        StreakDayState.Today -> {
            val density = LocalDensity.current
            val corner = FloveTheme.radii.sm
            val dash =
                with(density) {
                    PathEffect.dashPathEffect(floatArrayOf(todayDash.toPx(), todayDash.toPx()))
                }
            Box(
                side.drawBehind {
                    drawRoundRect(
                        color = c.peach,
                        cornerRadius = CornerRadius(corner.toPx()),
                        style = Stroke(width = todayBorder.toPx(), pathEffect = dash),
                    )
                },
            )
        }
    }
}

/** The flame tile of the streak card and the Home hero: 60 dp, `xl` radius, the warm gradient, a white icon. */
@Composable
fun WarmIconTile(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    Box(
        modifier
            .size(WarmTileSize)
            .clip(RoundedCornerShape(FloveTheme.radii.xl))
            .background(FloveBrushes.warm),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription, Modifier.size(WarmIconSize), tint = FloveTheme.colors.onAccent)
    }
}

private val SquareSize = 26.dp
private val CheckSize = 12.dp
private val todayBorder = 1.5.dp
private val todayDash = 4.dp
private const val FROZEN_FILL_ALPHA = 0.18f
private const val FROZEN_BORDER_ALPHA = 0.45f
private val WarmTileSize = 60.dp
private val WarmIconSize = 30.dp
