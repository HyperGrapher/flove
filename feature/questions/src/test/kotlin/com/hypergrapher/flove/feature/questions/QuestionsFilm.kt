@file:Suppress("MagicNumber")

package com.hypergrapher.flove.feature.questions

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.model.Answer
import com.hypergrapher.flove.core.model.QuestionKind
import com.hypergrapher.flove.core.model.ThreadMessage
import com.hypergrapher.flove.core.testing.film.FilmGames
import com.hypergrapher.flove.core.testing.film.FilmPhotos
import com.hypergrapher.flove.core.testing.film.film
import com.hypergrapher.flove.core.testing.sampleDailySet
import kotlinx.coroutines.delay
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The daily questions: one guess, answered and turned over. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class QuestionsFilm {
    @get:Rule(order = 0)
    val photos = FilmPhotos()

    @get:Rule(order = 1)
    val rule = createComposeRule()

    private val today =
        sampleDailySet().let { set ->
            val items = set.items
            set.copy(
                items =
                    listOf(
                        items[0].copy(
                            kind = QuestionKind.YesNo,
                            prompt = "Do you like surprises?",
                            options = emptyList(),
                            theirs = true,
                        ),
                        items[1].copy(
                            kind = QuestionKind.Guess,
                            prompt = "Where would {partner} love to wake up tomorrow?",
                            options = listOf("By the sea", "In a cabin", "In a new city", "At home"),
                            theirs = true,
                        ),
                        items[2].copy(
                            kind = QuestionKind.PickOne,
                            prompt = "Pick a trip",
                            options = listOf("Beach", "City", "Hiking"),
                            theirs = true,
                        ),
                        items[3].copy(theirs = true),
                    ),
            )
        }

    @Composable
    private fun Page() {
        var set by remember { mutableStateOf(today) }
        var picked by remember { mutableStateOf<Int?>(null) }
        var drafts by remember { mutableStateOf(QuestionDrafts()) }
        var open by remember { mutableStateOf(false) }
        var burst by remember { mutableStateOf(0) }
        Box(Modifier.fillMaxSize().background(FloveTheme.colors.bg)) {
            AnimatedContent(
                open,
                transitionSpec = {
                    (slideInHorizontally(tween(320)) { it / 3 } + fadeIn(tween(240))) togetherWith fadeOut(tween(200))
                },
                label = "page",
            ) { reveal ->
                if (reveal) {
                    LaunchedEffect(Unit) {
                        delay(420)
                        burst = 1
                    }
                    RevealContent(
                        RevealUiState(
                            item = set.items[1],
                            myId = "me",
                            myName = FilmGames.ME,
                            partnerName = FilmGames.PARTNER,
                            myAvatar = FilmGames.myAvatar,
                            partnerAvatar = FilmGames.partnerAvatar,
                            mine = Answer("set1", "q2", "me", 0, null),
                            theirs = Answer("set1", "q2", "partner", 0, null),
                            matched = true,
                            messages =
                                listOf(
                                    ThreadMessage(
                                        "m1",
                                        set.items[1].itemId,
                                        "partner",
                                        "How did you know?",
                                        FilmGames.now.minusSeconds(60),
                                    ),
                                ),
                            openedWith = 1,
                            burst = burst,
                        ),
                        RevealActions(),
                    )
                } else {
                    QuestionsContent(
                        QuestionsUiState(
                            set = set,
                            myName = FilmGames.ME,
                            partnerName = FilmGames.PARTNER,
                            myAvatar = FilmGames.myAvatar,
                            partnerAvatar = FilmGames.partnerAvatar,
                            loading = false,
                            expanded = picked ?: set.items.firstOrNull { !it.mine }?.position,
                            drafts = drafts,
                        ),
                        QuestionsActions(
                            onExpand = { picked = it },
                            onChoice = { id, n -> drafts = drafts.copy(choices = drafts.choices + (id to n)) },
                            onSubmit = { item ->
                                set = set.copy(items = set.items.map { if (it.itemId == item.itemId) it.copy(mine = true) else it })
                                picked = null
                            },
                            onOpenReveal = { open = true },
                        ),
                    )
                }
            }
        }
    }

    @Test fun answer() =
        rule.film("q_questions", content = { Page() }) {
            trackText("title", "Your turn!")
            trackText("card", "love to wake up")
            trackText("option", "By the sea")
            trackText("lock", "Lock in answer")
            trackText("see", "See answers")
            trackText("verdict", "You matched")
            trackText("chat", "How did you know?")
            hold(700)
            tap(text("love to wake up"), press = 112)
            hold(900)
            tap(text("By the sea"), press = 112)
            hold(450)
            scroll(330f, 800)
            hold(350)
            tap(text("Lock in answer"), press = 112)
            hold(1_100)
            val see = placeOf(text("See answers")).y
            if (see > 3_340f) scroll(300f, 700)
            if (see < 480f) scroll(-300f, 700)
            hold(120)
            tap(text("See answers"), press = 112)
            hold(2_900)
        }
}
