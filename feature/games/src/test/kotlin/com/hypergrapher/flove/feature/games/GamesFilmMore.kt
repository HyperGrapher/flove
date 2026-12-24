@file:Suppress("MagicNumber")

package com.hypergrapher.flove.feature.games

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.model.games.GameAnswer
import com.hypergrapher.flove.core.model.games.GameRound
import com.hypergrapher.flove.core.model.games.GameValue
import com.hypergrapher.flove.core.model.games.PromptBody
import com.hypergrapher.flove.core.model.games.RoundPrompt
import com.hypergrapher.flove.core.testing.GameFixtures
import com.hypergrapher.flove.core.testing.GrowFixtures
import com.hypergrapher.flove.core.testing.film.FilmGames
import com.hypergrapher.flove.core.testing.film.FilmScript
import com.hypergrapher.flove.core.testing.film.film
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.junit.Test

private const val PICKED = 420L
private const val TYPED = "That I'm bad at long phone calls."

/** Like the player of the other takes, with ratings, one written answer and wishes. */
@Composable
private fun PlayableMore(
    start: GameRound,
    from: RoundPlace,
    write: String? = null,
    opened: GameRound? = null,
) {
    var round by remember { mutableStateOf(start) }
    var place by remember { mutableStateOf(from) }
    var typed by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    fun change(
        id: String,
        to: (RoundPrompt) -> RoundPrompt,
    ) {
        round = round.copy(body = round.body.copy(prompts = round.prompts.map { if (it.id == id) to(it) else it }))
    }

    fun mine(
        id: String,
        value: GameValue,
    ) = change(id) { it.copy(mine = it.mine + (RoundPrompt.ROLE_SELF to GameAnswer(value))) }

    if (write != null) {
        LaunchedEffect(Unit) {
            delay(2_100)
            write.indices.forEach {
                typed = write.take(it + 1)
                delay(if (write[it] == ' ') 80 else 48)
            }
        }
    }
    val drafts = if (write != null) mapOf(round.prompts[1].id to typed) else emptyMap()
    Box(Modifier.fillMaxSize().background(FloveTheme.colors.bg)) {
        RoundContent(
            RoundUiState(
                round,
                RoundPages.page(round, place),
                FilmGames.people,
                GameFixtures.playing,
                drafts = drafts,
                seen = place.seen,
            ),
            RoundActions(
                onAnswer = { value, _ ->
                    val page = RoundPages.page(round, place) as RoundPage.Play
                    mine(round.prompts[page.index].id, value)
                    scope.launch {
                        delay(PICKED)
                        place = RoundPages.afterAnswer(round, place, false)
                    }
                },
                onRate = { id, n -> mine(id, GameValue(n = n)) },
                onShare = { id ->
                    val open = opened?.prompts?.first { it.id == id }
                    if (open != null) {
                        change(id) { open }
                        scope.launch {
                            delay(120)
                            place = place.copy(card = place.index)
                            delay(520)
                            place = place.copy(seen = place.seen + id)
                        }
                    }
                },
            ),
        )
    }
}

class GamesFilmMore : GamesTakes() {
    private fun FilmScript.swipe(
        on: String,
        dp: Float,
    ) {
        val at = placeOf(text(on), if (dp > 0) 0.25f else 0.75f)
        drag(at, at + Offset(dp * 4, 60f), 300) { it * it * (3 - 2 * it) }
    }

    private val talk =
        GameFixtures.inPlay(GameFixtures.deepTalk, 1).let {
            val all = it.prompts
            it.copy(body = it.body.copy(prompts = listOf(GameFixtures.deepTalk.prompts[0]) + all.drop(1)))
        }

    @Test fun deepTalk() =
        rule.film(
            "g_deeptalk",
            content = {
                PlayableMore(
                    talk,
                    RoundPlace(index = 1, seen = setOf(talk.prompts[0].id)),
                    TYPED,
                    GameFixtures.deepTalk,
                )
            },
        ) {
            trackText("prompt", "changed your mind about")
            trackText("share", "Share and open")
            trackText("mine", "bad at long phone calls")
            trackText("theirs", "I notice you more")
            hold(3_100)
            tap(text("Share and open"), press = 112)
            hold(4_200)
        }

    private val wishes =
        GrowFixtures.wishList.let { base ->
            fun wish(
                i: Int,
                text: String,
                icon: String,
                area: String,
            ) = base.prompts[i].copy(body = PromptBody(self = text, icon = icon), area = area)
            val cards =
                listOf(
                    wish(0, "Learning ten words of each other's language", "languages", "novelty"),
                    wish(1, "One night camping, even in a garden", "tent", "novelty"),
                    wish(2, "Learning a dance from a video", "music", "fun_play"),
                    wish(3, "Watching the sunset at the same time from wherever we are", "sunset", "distance"),
                    base.prompts[4],
                    base.prompts[5],
                )
            GameFixtures.inPlay(base.copy(body = base.body.copy(prompts = cards)), 0)
        }

    @Test fun wishPlay() =
        rule.film("g_wish_play", content = { PlayableMore(wishes, RoundPlace(index = 0)) }) {
            trackText("wish1", "Learning ten words")
            trackText("wish2", "One night camping")
            trackText("wish3", "Learning a dance")
            trackText("wish4", "Watching the sunset")
            trackText("only", "Only shared yeses are shown.")
            hold(800)
            swipe("Learning ten words", 215f)
            hold(1_650)
            tap(text("Maybe"), press = 112)
            hold(1_650)
            swipe("Learning a dance", -215f)
            hold(1_900)
        }

    private val rating =
        GameFixtures.inPlay(GrowFixtures.checkUp, 0).let { it.copy(body = it.body.copy(growth = null)) }

    @Test fun checkUp() =
        rule.film("g_checkup", content = { PlayableMore(rating, RoundPlace()) }) {
            trackText("title", "How does each part feel?")
            trackText("private", "Only you see your ratings")
            trackText("area", "Laughing together")
            hold(800)
            tap(described("Laughing together: Thriving"), press = 112)
            hold(600)
            tap(described("Feeling heard: Good"), press = 112)
            hold(600)
            scroll(330f, 900)
            hold(350)
            tap(described("Affection: Thriving"), press = 112)
            hold(600)
            tap(described("Time just for us: Wish we had more"), press = 112)
            hold(1_100)
        }

    @Test fun growth() =
        rule.film(
            "g_growth",
            settleMillis = 32,
            content = { PlayableMore(GrowFixtures.checkUp, RoundPlace()) },
        ) {
            trackText("eyebrow", "Strengths first")
            trackText("wish1", "one evening a week")
            trackText("wish2", "ate dinner without our phones")
            hold(2_300)
            scroll(440f, 1_200)
            hold(2_300)
        }
}
