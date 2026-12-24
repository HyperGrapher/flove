@file:Suppress("MagicNumber", "LongMethod", "TooManyFunctions")

package com.hypergrapher.flove.film

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import com.hypergrapher.flove.core.data.PartnerPlace
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.model.letters.LetterBody
import com.hypergrapher.flove.core.model.memories.Memory
import com.hypergrapher.flove.core.testing.film.FilmGames
import com.hypergrapher.flove.core.testing.film.FilmPhotos
import com.hypergrapher.flove.core.testing.film.FilmScript
import com.hypergrapher.flove.core.testing.film.film
import com.hypergrapher.flove.feature.calendar.ClockStyle
import com.hypergrapher.flove.feature.calendar.CalendarActions
import com.hypergrapher.flove.feature.calendar.CalendarContent
import com.hypergrapher.flove.feature.explore.ExploreActions
import com.hypergrapher.flove.feature.explore.ExploreContent
import com.hypergrapher.flove.feature.explore.ExploreRoutes
import com.hypergrapher.flove.feature.explore.ExploreUiState
import com.hypergrapher.flove.feature.feed.FeedContent
import com.hypergrapher.flove.feature.home.HomeContent
import com.hypergrapher.flove.feature.letters.LetterViewActions
import com.hypergrapher.flove.feature.letters.LetterViewContent
import com.hypergrapher.flove.feature.letters.LetterViewUiState
import com.hypergrapher.flove.feature.letters.LettersActions
import com.hypergrapher.flove.feature.letters.LettersContent
import com.hypergrapher.flove.feature.letters.LettersUiState
import com.hypergrapher.flove.feature.memories.MemoriesContent
import com.hypergrapher.flove.feature.memories.MemoryDetailContent
import com.hypergrapher.flove.feature.us.UsContent
import com.hypergrapher.flove.shell.MainShell
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

private val CLOCK = ClockStyle(Locale.UK, twentyFourHour = true)

/** The five tabs with their real screens; a memory and the calendar open on top, like in the app. */
@Composable
private fun Tabs(start: Int) {
    var tab by remember { mutableIntStateOf(start) }
    var memory by remember { mutableStateOf<Memory?>(null) }
    var calendar by remember { mutableStateOf(false) }
    var nudges by remember { mutableIntStateOf(2) }
    var hearts by remember { mutableIntStateOf(0) }
    var hearted by remember { mutableStateOf(false) }
    var day by remember { mutableStateOf(FilmDays.today) }
    MainShell(tab, { tab = it }, feedBadgeCount = 3, showTabBar = memory == null && !calendar) {
        val page: Any = memory ?: if (calendar) "calendar" else tab
        AnimatedContent(
            page,
            Modifier.background(FloveTheme.colors.bg),
            transitionSpec = {
                if (targetState is Int && initialState is Int) {
                    fadeIn(tween(220)) togetherWith fadeOut(tween(120))
                } else if (targetState is Int) {
                    (slideInHorizontally(tween(320)) { -it / 4 } + fadeIn(tween(200))) togetherWith
                        slideOutHorizontally(tween(320)) { it }
                } else {
                    slideInHorizontally(tween(340)) { it } togetherWith
                        (slideOutHorizontally(tween(340)) { -it / 4 } + fadeOut(tween(340)))
                }
            },
            label = "page",
        ) { shown ->
            Box(Modifier.fillMaxSize().background(FloveTheme.colors.bg)) {
                when (shown) {
                    0 -> {
                        HomeContent(
                            FilmDays.home.copy(nudgesToday = nudges),
                            burstTrigger = hearts,
                            comingUp = FilmDays.comingUp,
                            onNudge = {
                                nudges++
                                hearts++
                            },
                        )
                    }

                    1 -> {
                        ExploreContent(
                            ExploreUiState(
                                FilmDays.explore,
                                FilmDays.extras,
                                people = FilmGames.people,
                                partnerHere = PartnerPlace(null),
                                now = FilmGames.now,
                            ),
                            ExploreRoutes(),
                            ExploreActions(),
                        )
                    }

                    2 -> {
                        FeedContent(FilmDays.feed(hearted), onHeart = { hearted = true })
                    }

                    3 -> {
                        MemoriesContent(
                            FilmDays.memories,
                            onView = {},
                            onOpenMemory = { id -> memory = FilmDays.timeline.first { it.id == id } },
                            onAddMemory = {},
                        )
                    }

                    4 -> {
                        UsContent(FilmDays.us, onOpenCalendar = { calendar = true })
                    }

                    "calendar" -> {
                        CalendarContent(
                            FilmDays.calendar(day),
                            CLOCK,
                            CalendarActions(
                                onBack = { calendar = false },
                                onAdd = {},
                                onOpenEvent = { _, _ -> },
                                onPreviousMonth = {},
                                onNextMonth = {},
                                onSelect = { day = it },
                                onSetBirthday = {},
                                onRetry = {},
                            ),
                        )
                    }

                    is Memory -> {
                        MemoryDetailContent(
                            FilmDays.detail(shown),
                            Locale.UK,
                            onBack = { memory = null },
                            onMore = {},
                            onOpenPhoto = {},
                            onWriteSide = {},
                            onAskPartner = {},
                        )
                    }
                }
            }
        }
    }
}

/** The letters on the partner's phone: the list, the sealed letter, the open one. */
@Composable
private fun Letters() {
    var open by remember { mutableStateOf(false) }
    var opened by remember { mutableStateOf(false) }
    var opening by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    AnimatedContent(
        open,
        Modifier.background(FloveTheme.colors.bg),
        transitionSpec = {
            slideInHorizontally(tween(340)) { it } togetherWith
                (slideOutHorizontally(tween(340)) { -it / 4 } + fadeOut(tween(340)))
        },
        label = "letter",
    ) { reading ->
        Box(Modifier.fillMaxSize().background(FloveTheme.colors.bg)) {
            if (!reading) {
                LettersContent(
                    LettersUiState(
                        loaded = true,
                        myId = "partner",
                        partnerName = FilmGames.ME,
                        forYou = FilmDays.letters,
                        now = FilmGames.now,
                    ),
                    LettersActions(onBack = {}, onTab = {}, onWrite = {}, onOpenLetter = { open = true }),
                )
            } else {
                LetterViewContent(
                    LetterViewUiState(
                        loaded = true,
                        letter = if (opened) FilmDays.letterOpened else FilmDays.letters.first(),
                        myId = "partner",
                        partnerName = FilmGames.ME,
                        envelopeOpen = opened,
                        opening = opening,
                        body = LetterBody(FilmDays.letters.first().id, FilmDays.LETTER, null).takeIf { text },
                        photoUrl = "https://film.test/14".takeIf { text },
                        now = FilmGames.now,
                        dueForMe = true,
                    ),
                    LetterViewActions(
                        onBack = {},
                        onOpen = {
                            scope.launch {
                                opening = true
                                delay(260)
                                opening = false
                                opened = true
                                text = true
                            }
                        },
                        onDraft = {},
                        onSend = {},
                        onRetry = {},
                    ),
                )
            }
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
abstract class AppTakes {
    @get:Rule(order = 0)
    val photos = FilmPhotos()

    @get:Rule(order = 1)
    val rule = createComposeRule()

    protected fun tabs(
        name: String,
        start: Int,
        script: FilmScript.() -> Unit,
    ) = rule.film(name, settleMillis = 3_000, content = { Tabs(start) }, script = script)

    protected fun letters(
        name: String,
        script: FilmScript.() -> Unit,
    ) = rule.film(name, zone = "Europe/Berlin", content = { Letters() }, script = script)
}

class TabsFilmA : AppTakes() {
    @Test fun explore() =
        tabs("s08_explore", 0) {
            trackText("here", "is here")
            trackText("games", "Know Me")
            hold(500)
            tap(text("Explore"), press = 112)
            hold(1_500)
            scroll(330f, 900)
            hold(350)
            scroll(420f, 900)
            hold(350)
            scroll(460f, 900)
            hold(500)
            scroll(420f, 900)
            hold(700)
        }

    @Test fun letter() =
        letters("s04_letter") {
            trackText("title", FilmDays.LETTER_TITLE)
            hold(700)
            tap(text(FilmDays.LETTER_TITLE), press = 112)
            hold(1_500)
            tap(rule.onAllNodesWithText("Open").let { it[it.fetchSemanticsNodes().lastIndex] }, press = 112)
            hold(4_000)
        }
}

class TabsFilmB : AppTakes() {
    @Test fun home() =
        tabs("s16_home", 0) {
            hold(900)
            scroll(380f, 1_000)
            hold(450)
            scroll(420f, 1_000)
            hold(500)
            scroll(420f, 1_000)
            hold(700)
        }

    @Test fun us() =
        tabs("s21_us", 4) {
            hold(900)
            scroll(340f, 900)
            hold(400)
            scroll(420f, 900)
            hold(400)
            scroll(420f, 900)
            hold(700)
        }
}

class TabsFilmC : AppTakes() {
    @Test fun memories() =
        tabs("s18_memories", 3) {
            trackText("first", FilmDays.timeline.first().title)
            trackText("mine", FilmDays.SIDE_MINE.take(18))
            trackText("theirs", FilmDays.SIDE_THEIRS.take(18))
            hold(700)
            scroll(330f, 1_000)
            hold(500)
            scroll(-330f, 800)
            hold(400)
            tap(text(FilmDays.timeline.first().title), press = 112)
            hold(1_300)
            scroll(360f, 1_100)
            hold(1_800)
        }

    @Test fun calendar() =
        tabs("s19_calendar", 4) {
            trackText("next", FilmDays.NEXT_TITLE)
            hold(300)
            tap(text("Calendar"), press = 112)
            hold(1_700)
            scroll(300f, 900)
            hold(1_200)
        }
}

class TabsFilmD : AppTakes() {
    @Test fun feed() =
        tabs("s20_feed", 2) {
            hold(600)
            textOrNull("Heart it")?.let { tap(it, press = 112) }
            hold(800)
            scroll(360f, 900)
            hold(300)
            flick(300f)
            hold(1_600)
        }
}
