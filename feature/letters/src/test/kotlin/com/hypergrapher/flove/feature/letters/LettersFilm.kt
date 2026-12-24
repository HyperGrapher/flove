@file:Suppress("MagicNumber")

package com.hypergrapher.flove.feature.letters

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.hypergrapher.flove.core.designsystem.FloveSheetSurface
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.model.letters.Letter
import com.hypergrapher.flove.core.model.letters.LetterOccasion
import com.hypergrapher.flove.core.model.letters.LetterStatus
import com.hypergrapher.flove.core.model.letters.LetterTrigger
import com.hypergrapher.flove.core.testing.film.FilmGames
import com.hypergrapher.flove.core.testing.film.FilmPhotos
import com.hypergrapher.flove.core.testing.film.film
import kotlinx.coroutines.delay
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

private const val TITLE = "For a long night"
private const val BODY = "Close your eyes and breathe slowly.\nI'm only a call away, whatever time it is."

/** Writing a letter for a night without sleep, from the list to the seal. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class LettersFilm {
    @get:Rule(order = 0)
    val photos = FilmPhotos()

    @get:Rule(order = 1)
    val rule = createComposeRule()

    private val now = FilmGames.now

    private fun letter(
        id: String,
        mine: Boolean,
        title: String,
        occasion: LetterOccasion,
        mood: String?,
        status: LetterStatus,
        days: Long,
    ) = Letter(
        id = id,
        fromUser = if (mine) "me" else "partner",
        toUser = if (mine) "partner" else "me",
        title = title,
        occasion = occasion,
        trigger = if (mood == null) LetterTrigger.Anytime else LetterTrigger.Mood,
        openAt = null,
        triggerMoods = listOfNotNull(mood),
        status = status,
        sealedAt = now - Duration.ofDays(days),
        deliveredAt = (now - Duration.ofDays(days - 1)).takeIf { status != LetterStatus.Sealed },
        openedAt = (now - Duration.ofDays(days - 1)).takeIf { status == LetterStatus.Opened },
        createdAt = now - Duration.ofDays(days),
    )

    private val sent =
        listOf(
            letter("l1", true, "When you miss me", LetterOccasion.MissMe, "apart", LetterStatus.Sealed, 9),
            letter("l2", true, "For a grey day", LetterOccasion.FeelSad, "sad", LetterStatus.Sealed, 16),
            letter("l3", true, "Just because", LetterOccasion.Anytime, null, LetterStatus.Opened, 24),
        )
    private val received =
        listOf(
            letter("l4", false, "When you miss me", LetterOccasion.MissMe, "apart", LetterStatus.Sealed, 12),
            letter("l5", false, "For a hard day", LetterOccasion.FeelSad, "sad", LetterStatus.Opened, 30),
        )

    @Composable
    private fun BoxScope.Sheet(
        show: Boolean,
        content: @Composable ColumnScope.() -> Unit,
    ) {
        AnimatedVisibility(show, Modifier.matchParentSize(), enter = fadeIn(tween(220)), exit = fadeOut(tween(200))) {
            Box(Modifier.fillMaxSize().background(FloveTheme.colors.scrim))
        }
        AnimatedVisibility(
            show,
            Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(tween(320)) { it },
            exit = slideOutVertically(tween(240)) { it },
        ) {
            FloveSheetSurface(accent = FloveTheme.colors.peach) {
                Column(Modifier.fillMaxWidth().navigationBarsPadding(), content = content)
            }
        }
    }

    @Composable
    private fun Page() {
        var writing by remember { mutableStateOf(false) }
        var choosing by remember { mutableStateOf(false) }
        var confirming by remember { mutableStateOf(false) }
        var title by remember { mutableStateOf("") }
        var body by remember { mutableStateOf("") }
        var fromYou by remember { mutableStateOf(sent) }
        LaunchedEffect(writing) {
            if (writing) {
                delay(650)
                TITLE.indices.forEach {
                    title = TITLE.take(it + 1)
                    delay(46)
                }
                delay(260)
                BODY.indices.forEach {
                    body = BODY.take(it + 1)
                    delay(34)
                }
            }
        }
        Box(Modifier.fillMaxSize().background(FloveTheme.colors.bg)) {
            AnimatedContent(
                writing,
                transitionSpec = {
                    (slideInHorizontally(tween(320)) { if (targetState) it / 3 else -it / 3 } + fadeIn(tween(240)))
                        .togetherWith(fadeOut(tween(200)))
                },
                label = "page",
            ) { editor ->
                if (editor) {
                    WriterContent(
                        WriterUiState(
                            loading = false,
                            occasion = LetterOccasion.CantSleep,
                            partnerName = FilmGames.PARTNER,
                            title = title,
                            body = body,
                            premium = true,
                        ),
                        WriterActions(
                            onBack = {},
                            onTitle = {},
                            onBody = {},
                            onDate = {},
                            onTime = {},
                            onPickPhoto = {},
                            onRemovePhoto = {},
                            onOpenPremium = {},
                            onSeal = { confirming = true },
                            onConfirmSeal = {},
                            onConfirmDismiss = {},
                            onLimitDismiss = {},
                        ),
                    )
                } else {
                    LettersContent(
                        LettersUiState(
                            loaded = true,
                            myId = "me",
                            partnerName = FilmGames.PARTNER,
                            tab = LettersTab.FromYou,
                            forYou = received,
                            fromYou = fromYou,
                            now = now,
                        ),
                        LettersActions(
                            onBack = {},
                            onTab = {},
                            onWrite = { choosing = true },
                            onOpenLetter = {},
                        ),
                    )
                }
            }
            Sheet(choosing) {
                OccasionSheetContent {
                    choosing = false
                    writing = true
                }
            }
            Sheet(confirming) {
                SealConfirmContent(
                    FilmGames.PARTNER,
                    onConfirm = {
                        val new = letter("l0", true, TITLE, LetterOccasion.CantSleep, "sleep", LetterStatus.Sealed, 0)
                        fromYou = listOf(new) + sent
                        confirming = false
                        writing = false
                    },
                    onBack = {},
                )
            }
        }
    }

    @Test fun write() =
        rule.film("l_openwhen", content = { Page() }) {
            trackText("write", "Write a letter")
            trackText("moment", "you can’t sleep")
            trackText("title", TITLE)
            trackText("body", "Close your eyes")
            trackText("seal", "Seal letter")
            trackText("confirm", "Seal it")
            hold(700)
            tap(text("Write a letter"), press = 112)
            hold(1_500)
            tap(text("you can’t sleep"), press = 112)
            hold(5_300)
            tap(text("Seal letter"), press = 112)
            hold(1_300)
            tap(text("Seal it"), press = 112)
            hold(2_200)
        }
}
