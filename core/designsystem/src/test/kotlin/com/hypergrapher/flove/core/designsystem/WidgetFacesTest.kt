package com.hypergrapher.flove.core.designsystem

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.designsystem.widgets.FaceCard
import com.hypergrapher.flove.core.designsystem.widgets.FacePerson
import com.hypergrapher.flove.core.designsystem.widgets.HeartState
import com.hypergrapher.flove.core.designsystem.widgets.WidgetFace
import com.hypergrapher.flove.core.designsystem.widgets.WidgetFaceView
import com.hypergrapher.flove.core.model.widget.WidgetStyle
import com.hypergrapher.flove.core.testing.FloveDevice
import com.hypergrapher.flove.core.testing.FloveLocale
import com.hypergrapher.flove.core.testing.captureScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The faces of the home-screen widgets on a wallpaper, in the sizes launchers give them. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class WidgetFacesTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun love() = shoot(WidgetStyle.Love)

    @Test
    fun glass() = shoot(WidgetStyle.Glass)

    @Test
    fun warm() = shoot(WidgetStyle.Warm)

    @Test
    fun smallGerman() =
        compose.captureScreen("widget_faces_sizes", FloveDevice.Small, FloveLocale.De) {
            Wall {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WidgetFaceView(daysDe, WidgetStyle.Love, Modifier.size(128.dp, 124.dp))
                    WidgetFaceView(nextDe, WidgetStyle.Glass, Modifier.size(150.dp, 150.dp))
                }
                WidgetFaceView(feelingDe, WidgetStyle.Warm, Modifier.size(328.dp, 72.dp))
                WidgetFaceView(feelingDe, WidgetStyle.Love, Modifier.size(280.dp, 54.dp))
                WidgetFaceView(questionsDe, WidgetStyle.Love, Modifier.size(328.dp, 72.dp))
                WidgetFaceView(questionsDe, WidgetStyle.Glass, Modifier.size(280.dp, 54.dp))
                WidgetFaceView(inviteDe, WidgetStyle.Love, Modifier.size(280.dp, 60.dp))
            }
        }

    private fun shoot(style: WidgetStyle) =
        compose.captureScreen("widget_faces_${style.key}") {
            val square = DpSize(170.dp, 180.dp)
            val strip = DpSize(352.dp, 88.dp)
            Wall {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    WidgetFaceView(days, style, Modifier.size(square))
                    WidgetFaceView(next, style, Modifier.size(square))
                }
                WidgetFaceView(feeling, style, Modifier.size(strip))
                WidgetFaceView(questions, style, Modifier.size(strip))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    WidgetFaceView(today, style, Modifier.size(square))
                    WidgetFaceView(invite, style, Modifier.size(square))
                }
                WidgetFaceView(feeling.copy(heart = HeartState.Sending), style, Modifier.size(strip))
            }
        }

    @Composable
    private fun Wall(content: @Composable () -> Unit) {
        Box {
            Image(
                painterResource(R.drawable.home_hero_bg),
                null,
                Modifier.matchParentSize(),
                contentScale = ContentScale.Crop,
            )
            Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) { content() }
        }
    }

    private companion object {
        val ada = FacePerson("A", AvatarTone.Me)
        val deniz = FacePerson("D", AvatarTone.Partner)
        val some = listOf(FaceCard(true, true), FaceCard(false, true), FaceCard(false, true), FaceCard(false, true))
        val days = WidgetFace.Days("", "FLOVE", "959", "days together", "since May 1, 2024", ada, deniz)
        val next = WidgetFace.Countdown("", "NEXT TIME TOGETHER", "3", "days · Dinner", "Sat, Dec 19, 19:00")
        val today =
            WidgetFace.Countdown("", "NEXT TIME TOGETHER", "Today", "19:00 · Dinner by the river", null, today = true)
        val feeling =
            WidgetFace.Feeling(
                "",
                "DENIZ FEELS",
                "Excited",
                "Deniz is excited",
                "since 14:20",
                deniz,
                FloveIcons.Sparkles,
            )
        val questions =
            WidgetFace.Questions(
                "",
                "TODAY'S QUESTIONS",
                "Deniz is waiting for you",
                "3 questions left",
                some,
                true,
            )
        val invite = WidgetFace.Invite("", "Just you so far", "Invite your partner to fill this.", Scene.Hearts)
        val daysDe = WidgetFace.Days("", "FLOVE", "1.204", "Tage zusammen", "seit 1. Mai 2023", ada, deniz)
        val nextDe =
            WidgetFace.Countdown("", "WIEDER ZUSAMMEN", "Morgen", "19:00 · Abendessen am Fluss", "Sa., 19. Dez.")
        val feelingDe =
            WidgetFace.Feeling(
                "",
                "DENIZ FÜHLT SICH",
                "Braucht Aufmunterung",
                "Deniz braucht Aufmunterung",
                "seit 14:20",
                deniz,
                FloveIcons.Zap,
            )
        val questionsDe =
            WidgetFace.Questions("", "FRAGEN VON HEUTE", "Deniz wartet auf dich", "Noch 3 Fragen", some, true)
        val inviteDe =
            WidgetFace.Invite("", "Noch bist du allein hier", "Lade dein Gegenüber ein.", Scene.Hearts)
    }
}
