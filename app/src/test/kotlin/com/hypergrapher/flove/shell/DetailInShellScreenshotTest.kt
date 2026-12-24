package com.hypergrapher.flove.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.navigation3.runtime.NavKey
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.map.FloveMapState
import com.hypergrapher.flove.core.map.LocalMapSurface
import com.hypergrapher.flove.core.map.MapSketch
import com.hypergrapher.flove.core.model.DailySet
import com.hypergrapher.flove.core.model.NotificationPrefs
import com.hypergrapher.flove.core.model.games.GamePeople
import com.hypergrapher.flove.core.model.location.GeoPoint
import com.hypergrapher.flove.core.model.location.LocationSide
import com.hypergrapher.flove.core.model.location.LocationState
import com.hypergrapher.flove.core.model.location.SharedPosition
import com.hypergrapher.flove.core.model.memories.Memory
import com.hypergrapher.flove.core.model.memories.MemoryPhoto
import com.hypergrapher.flove.core.model.memories.MemorySide
import com.hypergrapher.flove.core.model.nav.JarKey
import com.hypergrapher.flove.core.model.nav.LocationKey
import com.hypergrapher.flove.core.model.nav.LocationMapKey
import com.hypergrapher.flove.core.model.nav.MemoriesKey
import com.hypergrapher.flove.core.model.nav.MemoryEditorKey
import com.hypergrapher.flove.core.model.nav.MemoryKey
import com.hypergrapher.flove.core.model.nav.MemoryPhotosKey
import com.hypergrapher.flove.core.model.nav.NotificationSettingsKey
import com.hypergrapher.flove.core.model.nav.PlaceEditorKey
import com.hypergrapher.flove.core.model.nav.PremiumKey
import com.hypergrapher.flove.core.model.nav.QuestionsKey
import com.hypergrapher.flove.core.model.nav.RevealKey
import com.hypergrapher.flove.core.model.nav.TonightKey
import com.hypergrapher.flove.core.model.nav.TopLevelKeys
import com.hypergrapher.flove.core.model.nav.UsKey
import com.hypergrapher.flove.core.model.rituals.Appreciation
import com.hypergrapher.flove.core.model.rituals.MyRating
import com.hypergrapher.flove.core.model.rituals.PartnerRating
import com.hypergrapher.flove.core.model.rituals.TonightState
import com.hypergrapher.flove.core.model.streak.CoupleStats
import com.hypergrapher.flove.core.model.streak.StreakDay
import com.hypergrapher.flove.core.model.streak.StreakDayStatus
import com.hypergrapher.flove.core.model.streak.StreakState
import com.hypergrapher.flove.core.model.streak.StreakToday
import com.hypergrapher.flove.core.testing.FloveDevice
import com.hypergrapher.flove.core.testing.FloveLocale
import com.hypergrapher.flove.core.testing.assertLastContentClearOfTabBar
import com.hypergrapher.flove.core.testing.assertNotUnderTabBar
import com.hypergrapher.flove.core.testing.captureScreen
import com.hypergrapher.flove.core.testing.sampleDailySet
import com.hypergrapher.flove.feature.home.HomeContent
import com.hypergrapher.flove.feature.home.HomeUiState
import com.hypergrapher.flove.feature.location.LocationActions
import com.hypergrapher.flove.feature.location.LocationContent
import com.hypergrapher.flove.feature.location.LocationUiState
import com.hypergrapher.flove.feature.location.MapActions
import com.hypergrapher.flove.feature.location.MapScreenContent
import com.hypergrapher.flove.feature.location.MapUiState
import com.hypergrapher.flove.feature.location.PlaceEditorActions
import com.hypergrapher.flove.feature.location.PlaceEditorContent
import com.hypergrapher.flove.feature.location.PlaceEditorUiState
import com.hypergrapher.flove.feature.memories.MEMORIES_ADD_TAG
import com.hypergrapher.flove.feature.memories.MemoriesContent
import com.hypergrapher.flove.feature.memories.MemoriesUiState
import com.hypergrapher.flove.feature.memories.MemoryDetailContent
import com.hypergrapher.flove.feature.memories.MemoryDetailState
import com.hypergrapher.flove.feature.memories.MemoryEditorActions
import com.hypergrapher.flove.feature.memories.MemoryEditorContent
import com.hypergrapher.flove.feature.memories.MemoryEditorState
import com.hypergrapher.flove.feature.memories.MemoryPhotosContent
import com.hypergrapher.flove.feature.premium.PremiumActions
import com.hypergrapher.flove.feature.premium.PremiumContent
import com.hypergrapher.flove.feature.premium.PremiumUiState
import com.hypergrapher.flove.feature.questions.QuestionsActions
import com.hypergrapher.flove.feature.questions.QuestionsContent
import com.hypergrapher.flove.feature.questions.QuestionsUiState
import com.hypergrapher.flove.feature.questions.RevealActions
import com.hypergrapher.flove.feature.questions.RevealContent
import com.hypergrapher.flove.feature.questions.RevealUiState
import com.hypergrapher.flove.feature.rituals.TONIGHT_SAVE_TAG
import com.hypergrapher.flove.feature.rituals.TonightContent
import com.hypergrapher.flove.feature.rituals.TonightUi
import com.hypergrapher.flove.feature.settings.NotificationSettingsContent
import com.hypergrapher.flove.feature.settings.NotificationSettingsUi
import com.hypergrapher.flove.feature.us.JarContent
import com.hypergrapher.flove.feature.us.JarUiState
import com.hypergrapher.flove.feature.us.UsContent
import com.hypergrapher.flove.feature.us.UsUiState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.LocalDate
import java.util.Locale

/**
 * Every pushed screen inside the shell (review M09 H3). A [TabNavigator] with the stack `[Home, <screen>]` decides
 * whether the tab bar shows, exactly like the app does, so a regression in the hiding logic changes the picture and
 * fails the layout checks. Sticky actions and the end of each page must never be under the bar.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class DetailInShellScreenshotTest {
    @get:Rule
    val rule = createComposeRule()

    private val day = LocalDate.of(2026, 12, 18)
    private val ratedAt = Instant.parse("2026-12-18T20:41:00Z")

    private fun navigatorOn(key: NavKey) =
        TabNavigator(
            tabs = TopLevelKeys,
            stacks = TopLevelKeys.map { mutableListOf(it) }.also { it[0].add(key) },
            currentIndex = mutableIntStateOf(0),
        )

    private fun shoot(
        name: String,
        device: FloveDevice,
        locale: FloveLocale,
        key: NavKey,
        scrollToEnd: Boolean = false,
        content: @Composable () -> Unit,
    ) {
        val navigator = navigatorOn(key)
        rule.captureScreen(name, device, locale, scrollToEnd = scrollToEnd, systemBars = true) {
            MainShell(
                selectedIndex = navigator.selectedIndex,
                onTabSelected = {},
                feedBadgeCount = 0,
                showTabBar = navigator.showsTabBar,
            ) {
                Box(Modifier.fillMaxSize().background(FloveTheme.colors.bg)) { content() }
            }
        }
    }

    private fun tonight(
        name: String,
        device: FloveDevice,
        locale: FloveLocale,
        state: TonightUi,
        scrollToEnd: Boolean = false,
    ) {
        shoot(name, device, locale, TonightKey, scrollToEnd) {
            TonightContent(state, {}, {}, {}, {}, {})
        }
        // locked days have no Save button (review M09 L3); the page end must still clear the bar
        if (state.locked) rule.assertLastContentClearOfTabBar() else rule.assertNotUnderTabBar(TONIGHT_SAVE_TAG)
    }

    private val empty = TonightUi(partnerName = "Deniz", state = TonightState(day, null, false, null, null))

    @Test fun tonightEmpty_modern_en() = tonight("DetailTonight_Empty", FloveDevice.Modern, FloveLocale.En, empty)

    @Test fun tonightEmpty_small_de() = tonight("DetailTonight_Empty", FloveDevice.Small, FloveLocale.De, empty)

    @Test fun tonightPartnerRatedFirst_small_de() =
        tonight(
            "DetailTonight_PartnerRatedFirst",
            FloveDevice.Small,
            FloveLocale.De,
            TonightUi(
                partnerName = "Deniz",
                state = TonightState(day, null, true, ratedAt, null),
            ),
        )

    @Test fun tonightWaiting_small_de() =
        tonight(
            "DetailTonight_Waiting",
            FloveDevice.Small,
            FloveLocale.De,
            TonightUi(
                partnerName = "Deniz",
                state = TonightState(day, MyRating(4, "Long walk"), false, null, null),
                rating = 4,
                line = "Long walk",
            ),
        )

    private val revealed =
        TonightUi(
            partnerName = "Deniz",
            state =
                TonightState(
                    day = day,
                    myRating = MyRating(4, "Long walk and good talks"),
                    partnerRated = true,
                    partnerRatedAt = ratedAt,
                    partnerRating = PartnerRating(3, "Tired, but happy"),
                ),
            rating = 4,
            line = "Long walk and good talks",
        )

    @Test fun tonightRevealed_modern_en() =
        tonight(
            "DetailTonight_Revealed",
            FloveDevice.Modern,
            FloveLocale.En,
            revealed,
        )

    @Test fun tonightRevealedEnd_small_de() =
        tonight("DetailTonight_Revealed", FloveDevice.Small, FloveLocale.De, revealed, scrollToEnd = true)

    private fun settings(
        device: FloveDevice,
        locale: FloveLocale,
        scrollToEnd: Boolean,
    ) {
        val prefs =
            NotificationPrefs(
                types = emptyMap(),
                quietStart = 22 * 60,
                quietEnd = 7 * 60,
                ritualReminder =
                    21 * 60,
            )
        shoot("DetailNotifications", device, locale, NotificationSettingsKey, scrollToEnd) {
            NotificationSettingsContent(
                state = NotificationSettingsUi(loaded = true, prefs = prefs),
                allowed = true,
                onBack = {},
                onSetType = { _, _ -> },
                onSetQuietHours = { _, _ -> },
                onSetRitualReminder = {},
            )
        }
        if (scrollToEnd) rule.assertLastContentClearOfTabBar()
    }

    @Test fun notifications_modern_en() = settings(FloveDevice.Modern, FloveLocale.En, scrollToEnd = false)

    @Test fun notificationsEnd_small_de() = settings(FloveDevice.Small, FloveLocale.De, scrollToEnd = true)

    private fun questionSet(): DailySet = sampleDailySet()

    @Test fun questions_small_de() {
        shoot("DetailQuestions", FloveDevice.Small, FloveLocale.De, QuestionsKey, scrollToEnd = true) {
            QuestionsContent(
                QuestionsUiState(set = questionSet(), partnerName = "Deniz", loading = false, expanded = null),
                QuestionsActions(),
            )
        }
        rule.assertLastContentClearOfTabBar()
    }

    @Test fun reveal_small_de() {
        val item = questionSet().items[1].copy(mine = false, theirs = false)
        shoot("DetailReveal", FloveDevice.Small, FloveLocale.De, RevealKey(item.itemId)) {
            RevealContent(
                RevealUiState(item = item, myId = "me", myName = "Ada", partnerName = "Deniz"),
                RevealActions(),
            )
        }
    }

    @Test fun premium_small_de() {
        shoot("DetailPremium", FloveDevice.Small, FloveLocale.De, PremiumKey(), scrollToEnd = true) {
            PremiumContent(PremiumUiState(partnerName = "Deniz"), PremiumActions())
        }
        rule.assertLastContentClearOfTabBar()
    }

    @Test fun homeRootKeepsItsBarAndEndsAboveIt() {
        // a tab root keeps its bar; the page end must scroll clear of it (contentBottomPadding)
        val navigator = TabNavigator(TopLevelKeys, TopLevelKeys.map { mutableListOf(it) }, mutableIntStateOf(0))
        val home =
            HomeUiState(
                myName = "Ada",
                partnerName = "Deniz",
                togetherSince = LocalDate.of(2025, 10, 30),
                daysTogether = 412,
            )
        rule.captureScreen("DetailRoot_Home", FloveDevice.Small, FloveLocale.De, scrollToEnd = true) {
            MainShell(0, {}, 0, showTabBar = navigator.showsTabBar) { HomeContent(home, animate = false) }
        }
        rule.assertLastContentClearOfTabBar()
    }

    // review M10 M4: the Jar is pushed (no tab bar) and its last note must scroll fully into view
    private fun jarNote(
        id: String,
        body: String,
        fromMe: Boolean = false,
    ) = Appreciation(
        id = id,
        fromUser = if (fromMe) "me" else "partner",
        toUser = if (fromMe) "partner" else "me",
        body = body,
        day = day,
        heartedAt = null,
        createdAt = ratedAt,
    )

    private fun jarState(notes: List<Appreciation>) =
        JarUiState(myId = "me", partnerName = "Deniz", notes = notes, notesInJar = notes.size, premium = false)

    private fun jar(
        name: String,
        device: FloveDevice,
        locale: FloveLocale,
        notes: List<Appreciation>,
    ) {
        shoot(name, device, locale, JarKey, scrollToEnd = true) { JarContent(jarState(notes)) }
        rule.assertLastContentClearOfTabBar()
    }

    private val manyNotes = List(10) { jarNote("n$it", "Thank you for note number $it, it made my day.", it % 3 == 0) }

    @Test fun jarEmpty_modern_en() = jar("DetailJar_Empty", FloveDevice.Modern, FloveLocale.En, emptyList())

    @Test fun jarEmpty_small_de() = jar("DetailJar_Empty", FloveDevice.Small, FloveLocale.De, emptyList())

    @Test fun jarFilled_modern_en() = jar("DetailJar_Filled", FloveDevice.Modern, FloveLocale.En, manyNotes)

    @Test fun jarFilled_small_de() = jar("DetailJar_Filled", FloveDevice.Small, FloveLocale.De, manyNotes)

    @Test fun usRootKeepsItsBarAndEndsAboveIt() {
        val navigator =
            TabNavigator(
                TopLevelKeys,
                TopLevelKeys.map { mutableListOf(it) },
                mutableIntStateOf(TopLevelKeys.indexOf(UsKey)),
            )
        val streak =
            StreakState(
                current = 18,
                longest = 18,
                freezesLeft = 0,
                freezesMax = 1,
                days = List(7) { StreakDay(day.minusDays(6L - it), if (it == 6) null else StreakDayStatus.Done) },
                today = StreakToday(day, meDone = true, partnerDone = false, done = false),
            )
        val us =
            UsUiState(
                myId = "me",
                myName = "Ada",
                partnerName = "Deniz",
                togetherSince = LocalDate.of(2025, 10, 30),
                daysTogether = 416,
                today = day,
                streak = streak,
                stats = CoupleStats(34, 28, 19, 12, 9),
                latestNote = jarNote("n1", "Thank you for the long walk home."),
            )
        rule.captureScreen("DetailRoot_Us", FloveDevice.Small, FloveLocale.De, scrollToEnd = true) {
            MainShell(navigator.selectedIndex, {}, 0, showTabBar = navigator.showsTabBar) { UsContent(us) }
        }
        rule.assertLastContentClearOfTabBar()
    }

    // review M11 H4: the Memories tab keeps its bar, and its add button sits above it (with system bars)
    private val stamp = Instant.parse("2026-12-19T20:00:00Z")

    private fun memory(
        id: String,
        title: String,
        on: LocalDate,
        photos: Int,
        sides: List<String>,
    ) = Memory(
        id = id,
        title = title,
        happenedOn = on,
        placeName = "Karaköy",
        createdBy = "partner",
        coverPhotoId = if (photos > 0) "$id-p0" else null,
        photos = List(photos) { MemoryPhoto("$id-p$it", id, "couple1/memories/$id/$it.webp", 1200, 900, it) },
        sides = sides.map { MemorySide(id, it, "A side of $title", stamp) },
        createdAt = stamp,
        updatedAt = stamp,
    )

    private val memoriesList =
        listOf(
            memory("m1", "Rooftop dinner, finally", LocalDate.of(2026, 12, 6), 5, listOf("me", "partner")),
            memory("m2", "First trip to Kaş", LocalDate.of(2026, 12, 1), 3, listOf("partner")),
            memory("m3", "Rainy day at home", LocalDate.of(2026, 11, 22), 0, listOf("me")),
            memory("m4", "The market in Kadıköy", LocalDate.of(2026, 11, 9), 2, listOf("me", "partner")),
            memory("m5", "A very long walk by the sea", LocalDate.of(2026, 10, 18), 1, listOf("partner")),
        )

    private fun memoriesTab(
        name: String,
        device: FloveDevice,
        locale: FloveLocale,
    ) {
        val navigator =
            TabNavigator(
                TopLevelKeys,
                TopLevelKeys.map { mutableListOf(it) },
                mutableIntStateOf(TopLevelKeys.indexOf(MemoriesKey)),
            )
        val state =
            MemoriesUiState(
                memories = memoriesList,
                myId = "me",
                myName = "Ada",
                partnerId = "partner",
                partnerName = "Deniz",
            )
        rule.captureScreen(name, device, locale, systemBars = true) {
            MainShell(navigator.selectedIndex, {}, 0, showTabBar = navigator.showsTabBar) {
                MemoriesContent(state, onView = {}, onOpenMemory = {}, onAddMemory = {}, onOpenPremium = {})
            }
        }
        rule.assertNotUnderTabBar(MEMORIES_ADD_TAG)
    }

    @Test fun memoriesTab_modern_en() = memoriesTab("DetailMemories_Tab", FloveDevice.Modern, FloveLocale.En)

    @Test fun memoriesTab_small_de() = memoriesTab("DetailMemories_Tab", FloveDevice.Small, FloveLocale.De)

    private fun memoryDetail(
        name: String,
        device: FloveDevice,
        locale: FloveLocale,
        memory: Memory,
    ) {
        shoot(name, device, locale, MemoryKey(memory.id), scrollToEnd = true) {
            MemoryDetailContent(
                state =
                    MemoryDetailState(
                        memory = memory,
                        myId = "me",
                        myName = "Ada",
                        partnerId = "partner",
                        partnerName = "Deniz",
                    ),
                locale = if (locale == FloveLocale.De) Locale.GERMANY else Locale.US,
                onBack = {},
                onMore = {},
                onOpenPhoto = {},
                onWriteSide = {},
                onAskPartner = {},
            )
        }
        rule.assertLastContentClearOfTabBar()
    }

    @Test fun memoryBoth_small_de() =
        memoryDetail(
            "DetailMemory_Both",
            FloveDevice.Small,
            FloveLocale.De,
            memoriesList[0],
        )

    @Test fun memoryMySideMissing_small_de() =
        memoryDetail("DetailMemory_MySideMissing", FloveDevice.Small, FloveLocale.De, memoriesList[1])

    @Test fun memoryMySideMissing_modern_en() =
        memoryDetail("DetailMemory_MySideMissing", FloveDevice.Modern, FloveLocale.En, memoriesList[1])

    @Test fun memoryEditor_small_de() {
        shoot("DetailMemory_Editor", FloveDevice.Small, FloveLocale.De, MemoryEditorKey(null), scrollToEnd = true) {
            MemoryEditorContent(
                state = MemoryEditorState(date = LocalDate.of(2026, 12, 20), today = LocalDate.of(2026, 12, 20)),
                actions = MemoryEditorActions(),
            )
        }
        rule.assertLastContentClearOfTabBar()
    }

    @Test fun memoryViewer_small_de() {
        val memory = memoriesList[0]
        shoot("DetailMemory_Viewer", FloveDevice.Small, FloveLocale.De, MemoryPhotosKey(memory.id, 0)) {
            MemoryPhotosContent(photos = memory.photos, urls = emptyMap(), startIndex = 0, onBack = {})
        }
        rule.assertLastContentClearOfTabBar()
    }

    private val sharing =
        LocationState(
            active = true,
            me = LocationSide(consented = true, position = SharedPosition(52.4910, 13.3920, 9.6f, 80, ratedAt)),
            partner =
                LocationSide(
                    consented = true,
                    position = SharedPosition(52.5210, 13.4090, 12.6f, 64, ratedAt.minusSeconds(120)),
                ),
        )
    private val ada = GamePeople("me", "partner", "Ada", "Deniz")

    @Test fun location_small_de() {
        shoot("DetailLocation", FloveDevice.Small, FloveLocale.De, LocationKey, scrollToEnd = true) {
            LocationContent(
                LocationUiState(loaded = true, premium = true, location = sharing, people = ada, now = ratedAt),
                LocationActions(),
            )
        }
        rule.assertLastContentClearOfTabBar()
    }

    @Test fun map_small_de() {
        shoot("DetailMap", FloveDevice.Small, FloveLocale.De, LocationMapKey) {
            CompositionLocalProvider(LocalMapSurface provides { s, c, i, _, m -> MapSketch(s, c, i, m) }) {
                MapScreenContent(MapUiState(true, sharing, ada, now = ratedAt), MapActions())
            }
        }
        rule.assertLastContentClearOfTabBar()
    }

    @Test fun place_small_de() {
        shoot("DetailPlace", FloveDevice.Small, FloveLocale.De, PlaceEditorKey(null), scrollToEnd = true) {
            CompositionLocalProvider(LocalMapSurface provides { s, c, i, _, m -> MapSketch(s, c, i, m) }) {
                PlaceEditorContent(
                    PlaceEditorUiState(
                        loaded = true,
                        name = "Zuhause",
                        point = GeoPoint(52.491, 13.392),
                        partnerName = "Deniz",
                    ),
                    remember { FloveMapState(GeoPoint(52.491, 13.392), FloveMapState.NEAR) },
                    PlaceEditorActions(),
                )
            }
        }
        rule.assertLastContentClearOfTabBar()
    }
}
