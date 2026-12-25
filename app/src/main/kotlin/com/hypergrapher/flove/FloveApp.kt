@file:Suppress("TooManyFunctions") // the one place that knows where every screen leads

package com.hypergrapher.flove

import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.hypergrapher.flove.core.model.OpenTarget
import com.hypergrapher.flove.core.model.music.SongPlace
import com.hypergrapher.flove.core.model.nav.BucketListKey
import com.hypergrapher.flove.core.model.nav.CalendarKey
import com.hypergrapher.flove.core.model.nav.CheckInKey
import com.hypergrapher.flove.core.model.nav.ClipKey
import com.hypergrapher.flove.core.model.nav.ClipsKey
import com.hypergrapher.flove.core.model.nav.CommonSongsKey
import com.hypergrapher.flove.core.model.nav.CupKey
import com.hypergrapher.flove.core.model.nav.DateIdeasKey
import com.hypergrapher.flove.core.model.nav.EventEditorKey
import com.hypergrapher.flove.core.model.nav.EventKey
import com.hypergrapher.flove.core.model.nav.ExploreKey
import com.hypergrapher.flove.core.model.nav.GameHistoryKey
import com.hypergrapher.flove.core.model.nav.GameLearnedKey
import com.hypergrapher.flove.core.model.nav.GameTypeKey
import com.hypergrapher.flove.core.model.nav.GuessKey
import com.hypergrapher.flove.core.model.nav.HomeKey
import com.hypergrapher.flove.core.model.nav.HumKey
import com.hypergrapher.flove.core.model.nav.HumRecordKey
import com.hypergrapher.flove.core.model.nav.JarKey
import com.hypergrapher.flove.core.model.nav.LetterKey
import com.hypergrapher.flove.core.model.nav.LetterWriterKey
import com.hypergrapher.flove.core.model.nav.LettersKey
import com.hypergrapher.flove.core.model.nav.ListenKey
import com.hypergrapher.flove.core.model.nav.ListenQueueKey
import com.hypergrapher.flove.core.model.nav.LocationKey
import com.hypergrapher.flove.core.model.nav.LocationMapKey
import com.hypergrapher.flove.core.model.nav.MemoriesKey
import com.hypergrapher.flove.core.model.nav.MemoryEditorKey
import com.hypergrapher.flove.core.model.nav.MemoryKey
import com.hypergrapher.flove.core.model.nav.MemoryPhotosKey
import com.hypergrapher.flove.core.model.nav.PlaceEditorKey
import com.hypergrapher.flove.core.model.nav.PremiumKey
import com.hypergrapher.flove.core.model.nav.QuestionHistoryKey
import com.hypergrapher.flove.core.model.nav.QuestionsKey
import com.hypergrapher.flove.core.model.nav.RepairGuideKey
import com.hypergrapher.flove.core.model.nav.RevealKey
import com.hypergrapher.flove.core.model.nav.RoundIntroKey
import com.hypergrapher.flove.core.model.nav.RoundKey
import com.hypergrapher.flove.core.model.nav.SettingsKey
import com.hypergrapher.flove.core.model.nav.ShareSongKey
import com.hypergrapher.flove.core.model.nav.SongKey
import com.hypergrapher.flove.core.model.nav.SongsKey
import com.hypergrapher.flove.core.model.nav.TonightKey
import com.hypergrapher.flove.core.model.nav.TopLevelKeys
import com.hypergrapher.flove.core.model.nav.UsKey
import com.hypergrapher.flove.core.model.nav.WhoKey
import com.hypergrapher.flove.core.model.nav.WhoRoundKey
import com.hypergrapher.flove.core.model.nav.YourSpotifyKey
import com.hypergrapher.flove.core.notifications.PendingOpen
import com.hypergrapher.flove.core.notifications.VisibleScreens
import com.hypergrapher.flove.core.ui.DevToolsEntry
import com.hypergrapher.flove.core.ui.songs.LocalSongPlayer
import com.hypergrapher.flove.core.ui.songs.SongMiniPlayer
import com.hypergrapher.flove.feature.auth.AuthFlow
import com.hypergrapher.flove.feature.calendar.calendarEntries
import com.hypergrapher.flove.feature.explore.ExploreRoutes
import com.hypergrapher.flove.feature.explore.exploreEntries
import com.hypergrapher.flove.feature.extras.ExtrasRoutes
import com.hypergrapher.flove.feature.extras.extrasEntries
import com.hypergrapher.flove.feature.feed.FeedBadgeViewModel
import com.hypergrapher.flove.feature.feed.feedEntry
import com.hypergrapher.flove.feature.games.RoundRoutes
import com.hypergrapher.flove.feature.games.gamesEntries
import com.hypergrapher.flove.feature.home.ComingUpActions
import com.hypergrapher.flove.feature.home.homeEntry
import com.hypergrapher.flove.feature.letters.letterEntries
import com.hypergrapher.flove.feature.location.locationEntries
import com.hypergrapher.flove.feature.memories.memoriesEntry
import com.hypergrapher.flove.feature.memories.memoryEntries
import com.hypergrapher.flove.feature.music.HomeSongsRoutes
import com.hypergrapher.flove.feature.music.ListenBanner
import com.hypergrapher.flove.feature.music.ListenHost
import com.hypergrapher.flove.feature.music.ListenMiniBar
import com.hypergrapher.flove.feature.music.LocalListen
import com.hypergrapher.flove.feature.music.SongPlayerHost
import com.hypergrapher.flove.feature.music.songEntries
import com.hypergrapher.flove.feature.premium.premiumEntry
import com.hypergrapher.flove.feature.questions.questionsEntries
import com.hypergrapher.flove.feature.rituals.tonightEntry
import com.hypergrapher.flove.feature.settings.FarewellOverlay
import com.hypergrapher.flove.feature.settings.settingsEntries
import com.hypergrapher.flove.feature.songgames.SongGameRoutes
import com.hypergrapher.flove.feature.songgames.songGamesEntries
import com.hypergrapher.flove.feature.us.jarEntry
import com.hypergrapher.flove.feature.us.usEntry
import com.hypergrapher.flove.shell.MainShell
import com.hypergrapher.flove.shell.OnboardingHost
import com.hypergrapher.flove.shell.PairingHost
import com.hypergrapher.flove.shell.TabNavigator
import com.hypergrapher.flove.start.AppStartState
import com.hypergrapher.flove.start.AppStartViewModel
import com.hypergrapher.flove.start.BackendNotConfiguredScreen
import com.hypergrapher.flove.start.LoadFailedScreen
import com.hypergrapher.flove.widget.WidgetState.Companion.show
import com.hypergrapher.flove.widget.widgetsEntry

/** Root of the app UI: sign-in, set-up and pairing, then the five tabs. */
@Composable
fun FloveApp(
    startViewModel: AppStartViewModel,
    devTools: Set<DevToolsEntry> = emptySet(),
    pendingOpen: PendingOpen,
    visibleScreens: VisibleScreens,
) {
    val start by startViewModel.state.collectAsStateWithLifecycle()
    val sessionKey by startViewModel.sessionKey.collectAsStateWithLifecycle()
    val activity = LocalActivity.current as ComponentActivity
    // The phone's language or time zone may have changed while the app was in the background (review H1).
    LifecycleEventEffect(Lifecycle.Event.ON_START) { startViewModel.onAppStart() }
    SessionScope(sessionKey, activity) {
        Box(Modifier.fillMaxSize()) {
            FarewellOverlay { AppRoute(start, startViewModel, pendingOpen, visibleScreens) }
            // Dev builds only: DevTools and Test partner, opened from Settings (docs/plan/M04a-solo-testing.md).
            if (start !is AppStartState.Loading) devTools.forEach { it.Overlay() }
        }
    }
}

@Composable
private fun AppRoute(
    start: AppStartState,
    startViewModel: AppStartViewModel,
    pendingOpen: PendingOpen,
    visibleScreens: VisibleScreens,
) {
    when (val route = start) {
        AppStartState.Loading -> {
            Unit
        }

        // the splash screen is still showing
        is AppStartState.NotConfigured -> {
            BackendNotConfiguredScreen(route.missing)
        }

        AppStartState.SignedOut -> {
            AuthFlow()
        }

        AppStartState.LoadFailed -> {
            LoadFailedScreen(
                onRetry = startViewModel::refreshNow,
                onSignOut = startViewModel::signOut,
            )
        }

        AppStartState.Onboarding -> {
            OnboardingHost()
        }

        AppStartState.Pairing -> {
            PairingHost()
        }

        AppStartState.Main -> {
            MainTabs(pendingOpen, visibleScreens)
        }
    }
}

/** The editor as Reveal's "Make it a date" opens it: a date for both, with the question in the notes (L14). */
private fun makeDateKey(question: String) =
    EventEditorKey(presetKind = "date", presetTogether = true, presetNotes = question)

/** Five tab back stacks in a Navigation 3 host, under the floating tab bar. */
@Composable
internal fun MainTabs(
    pendingOpen: PendingOpen,
    visibleScreens: VisibleScreens,
) {
    val stacks = TopLevelKeys.map { key -> rememberNavBackStack(key) }
    val currentIndex = rememberSaveable { mutableIntStateOf(0) }
    val navigator =
        remember(stacks, currentIndex) {
            @Suppress("UNCHECKED_CAST")
            TabNavigator(TopLevelKeys, stacks as List<MutableList<NavKey>>, currentIndex)
        }

    // At a tab root other than Home, Back goes to Home. At Home the handler is off and the system closes the app.
    BackHandler(enabled = navigator.canHandleBack && navigator.currentStack.size == 1) { navigator.back() }

    // A tapped notification opens its screen on top of Home, once the main screens are up.
    val pending by pendingOpen.target.collectAsStateWithLifecycle()
    LaunchedEffect(pending) {
        val target = pending ?: return@LaunchedEffect
        pendingOpen.consume()
        navigator.select(0) // the Home tab
        navigator.openTarget(target, pendingOpen)
    }

    SharedSongs(navigator)

    // The screen on top is what a push for it would duplicate; notifications skip it while the app is in front.
    val top = navigator.currentStack.lastOrNull()
    LaunchedEffect(top) { visibleScreens.show(top.toOpenTarget()) }
    DisposableEffect(Unit) { onDispose { visibleScreens.show(null) } }

    val feedBadge by hiltViewModel<FeedBadgeViewModel>().needsYouCount.collectAsStateWithLifecycle()
    SongPlayerHost {
        ListenHost(onOpen = navigator::openListening) {
            MainScreens(navigator, pendingOpen, feedBadge)
        }
    }
}

/** The tabs, with what Spotify plays above the bar and my partner's invitation over all of them. */
@Composable
private fun MainScreens(
    navigator: TabNavigator,
    pendingOpen: PendingOpen,
    feedBadge: Int,
) {
    val listeningPage = navigator.currentStack.any { it == ListenKey }
    Box(Modifier.fillMaxSize()) {
        MainShell(
            selectedIndex = navigator.selectedIndex,
            onTabSelected = navigator::select,
            feedBadgeCount = feedBadge,
            showTabBar = navigator.showsTabBar,
            miniPlayer = miniPlayer(navigator),
        ) {
            NavDisplay(
                backStack = navigator.displayStack,
                onBack = { navigator.back() },
                entryDecorators =
                    listOf(
                        rememberSaveableStateHolderNavEntryDecorator(),
                        rememberViewModelStoreNavEntryDecorator(),
                    ),
                entryProvider =
                    entryProvider {
                        homeTabScreens(navigator)
                        settingsEntries(onBack = { navigator.back() }, onOpen = { navigator.push(it) })
                        widgetsEntry(onBack = { navigator.back() })
                        questionsEntries(
                            onBack = { navigator.back() },
                            onOpenReveal = { itemId -> navigator.push(RevealKey(itemId)) },
                            onOpenHistory = { navigator.push(QuestionHistoryKey) },
                            onOpenPremium = { feature -> navigator.push(PremiumKey(feature.id)) },
                            onSaveAsMemory = { title -> navigator.push(MemoryEditorKey(prefillTitle = title)) },
                            onMakeDate = { question -> navigator.push(makeDateKey(question)) },
                        )
                        premiumEntry(onBack = { navigator.back() })
                        exploreTabScreens(navigator)
                        feedEntry(onOpenTarget = { target -> navigator.openTarget(target, pendingOpen) })
                        memoriesEntry(
                            onOpenMemory = { navigator.push(MemoryKey(it)) },
                            onAddMemory = { navigator.push(MemoryEditorKey()) },
                            onOpenPremium = { navigator.push(PremiumKey(it.id)) },
                        )
                        memoryEntries(
                            onBack = { navigator.back() },
                            onEdit = { navigator.push(MemoryEditorKey(memoryId = it)) },
                            onOpenPhoto = { memoryId, index -> navigator.push(MemoryPhotosKey(memoryId, index)) },
                            onOpenPremium = { navigator.push(PremiumKey(it.id)) },
                        )
                        calendarEntries(
                            onBack = { navigator.back() },
                            onOpenEditor = { navigator.push(it) },
                            onOpenEvent = { id, day -> navigator.push(EventKey(id, day)) },
                        )
                        usTabScreens(navigator)
                        songScreens(navigator)
                    },
            )
        }
        ListenBanner(visible = !listeningPage, onOpen = navigator::openListening)
    }
}

/** The song that Flove started, while Spotify plays it; null puts the bar away. */
@Composable
private fun miniPlayer(navigator: TabNavigator): (@Composable () -> Unit)? {
    if (LocalListen.current.running) return { ListenMiniBar(onOpen = navigator::openListening) }
    if (!LocalSongPlayer.current.playback.barVisible) return null
    return { SongMiniPlayer(onOpen = { id -> navigator.push(if (id != null) SongKey(id) else SongsKey) }) }
}

/** The page of "Listen together" is there once, however one gets to it. */
private fun TabNavigator.openListening() {
    if (currentStack.lastOrNull() != ListenKey) push(ListenKey)
}

/** A song shared from a music app opens the share sheet over whatever is open. */
@Composable
private fun SharedSongs(navigator: TabNavigator) {
    val shared = hiltViewModel<SharedSongViewModel>()
    val song by shared.pending.collectAsStateWithLifecycle()
    LaunchedEffect(song) {
        val waiting = song ?: return@LaunchedEffect
        shared.taken()
        if (navigator.currentStack.lastOrNull() is ShareSongKey) navigator.back()
        navigator.push(ShareSongKey(waiting.text, waiting.subject))
    }
}

/** Our songs, one song and the share sheet. A song that was sent shows where it went: on Home, or in Our songs. */
private fun EntryProviderScope<NavKey>.songScreens(navigator: TabNavigator) {
    songEntries(
        onBack = { navigator.back() },
        onOpenSong = { navigator.push(SongKey(it)) },
        onAddSong = { navigator.push(ShareSongKey()) },
        onHum = { navigator.push(HumRecordKey()) },
        onOpenAccount = { navigator.push(YourSpotifyKey) },
        onOpenCommon = { navigator.push(CommonSongsKey) },
        onOpenQueue = { navigator.push(ListenQueueKey) },
        onSent = { place ->
            navigator.back()
            when {
                place != SongPlace.OnlyOurs -> navigator.select(TopLevelKeys.indexOf(HomeKey))
                navigator.currentStack.lastOrNull() != SongsKey -> navigator.push(SongsKey)
            }
        },
    )
}

/** The Home tab and Tonight. */
private fun EntryProviderScope<NavKey>.homeTabScreens(navigator: TabNavigator) {
    homeEntry(
        onOpenQuestions = { navigator.push(QuestionsKey) },
        onOpenPremium = { navigator.push(PremiumKey()) },
        onOpenTonight = { navigator.push(TonightKey) },
        onOpenUs = { navigator.select(TopLevelKeys.indexOf(UsKey)) },
        onOpenMemory = { navigator.push(MemoryKey(it)) },
        onOpenLocation = { map -> navigator.openLocation(map) },
        comingUpActions = navigator.comingUpActions(),
        songRoutes =
            HomeSongsRoutes(
                onOpenSongs = { navigator.push(SongsKey) },
                onOpenSong = { navigator.push(SongKey(it)) },
                onPick = { moment -> navigator.push(ShareSongKey(moment = moment)) },
                onSharing = { navigator.push(YourSpotifyKey) },
            ),
    )
    tonightEntry(onBack = { navigator.back() })
}

/** The Explore tab, the rounds and what goes beyond games. */
private fun EntryProviderScope<NavKey>.exploreTabScreens(navigator: TabNavigator) {
    exploreEntries(navigator.exploreRoutes(), onBack = { navigator.back() })
    gamesEntries(navigator.roundRoutes())
    extrasEntries(navigator.extrasRoutes())
    songGamesEntries(navigator.songGameRoutes())
}

/** Where Explore, the type pages and history lead. */
private fun TabNavigator.exploreRoutes() =
    ExploreRoutes(
        onRound = { push(RoundKey(it)) },
        onIntro = { deck, live -> push(RoundIntroKey(deck, live)) },
        onType = { push(GameTypeKey(it.key)) },
        onHistory = { push(GameHistoryKey(it?.key)) },
        onPremium = { push(PremiumKey()) },
        onLearned = { push(GameLearnedKey) },
        onPlan = { push(EventEditorKey(presetKind = "plan", presetTitle = it)) },
        onCheckIn = { push(CheckInKey()) },
        onCup = { push(CupKey) },
        onDates = { push(DateIdeasKey()) },
        onBucketList = { push(BucketListKey) },
        onRepair = { push(RepairGuideKey) },
        onHum = { push(HumKey) },
        onClips = { push(ClipsKey) },
        onWho = { push(WhoKey) },
    )

/** The check-in, date ideas, cups, bucket list and repair guide (M16). */
private fun TabNavigator.extrasRoutes() =
    ExtrasRoutes(
        onBack = { back() },
        onPlan = { title, notes ->
            push(EventEditorKey(presetKind = "date", presetTitle = title, presetTogether = true, presetNotes = notes))
        },
        onLearned = { push(GameLearnedKey) },
        onPremium = { push(PremiumKey()) },
    )

/** The song games. What was sent leads to the page of its game, which shows it on its way. */
private fun TabNavigator.songGameRoutes() =
    SongGameRoutes(
        onBack = { back() },
        onRecord = { title, artist -> push(HumRecordKey(title, artist)) },
        onSent = { sentTo(HumKey) },
        onClipSent = { sentTo(ClipsKey) },
        onClip = { push(ClipKey) },
        onWho = { push(WhoKey) },
        onWhoRound = { push(WhoRoundKey(it)) },
        onAddSong = { push(ShareSongKey()) },
        onRound = { push(GuessKey(it)) },
        onPremium = { push(PremiumKey()) },
    )

private fun TabNavigator.sentTo(game: NavKey) {
    back()
    // "Your turn" came from a round, and "Hum this one instead" from the picker: both are done with
    while (currentStack.lastOrNull().let { it is GuessKey || it == ClipKey }) back()
    if (currentStack.lastOrNull() != game) push(game)
}

private fun TabNavigator.roundRoutes() =
    RoundRoutes(
        onClose = { back() },
        onRound = { replaceTop(RoundKey(it)) },
        onHistory = { replaceTop(GameHistoryKey(it?.key)) },
        onPremium = { push(PremiumKey()) },
        onPlanCall = { push(EventEditorKey(presetKind = "plan", presetTitle = it)) },
        onPlan = { push(EventEditorKey(presetKind = "plan", presetTitle = it)) },
        onRepairGuide = { push(RepairGuideKey) },
    )

/** The [map] stands on the Location page, so Back leads to its settings. */
private fun TabNavigator.openLocation(map: Boolean) {
    push(LocationKey)
    if (map) push(LocationMapKey)
}

/** Where Home's "Coming up" leads: the calendar, one day of an event, or the editor. */
private fun TabNavigator.comingUpActions() =
    ComingUpActions(
        onOpenCalendar = { push(CalendarKey) },
        onOpenEvent = { id, day -> push(EventKey(id, day.toString())) },
        onPlan = { push(EventEditorKey(presetTogether = true)) },
    )

/** The Us tab and the screens pushed from it: the jar, the letters, the letter view and the Writer. */
private fun EntryProviderScope<NavKey>.usTabScreens(navigator: TabNavigator) {
    usEntry(
        onOpenLetters = { navigator.push(LettersKey) },
        onOpenJar = { navigator.push(JarKey) },
        onOpenPremium = { navigator.push(PremiumKey()) },
        onOpenSettings = { navigator.push(SettingsKey) },
        onOpenCalendar = { navigator.push(CalendarKey) },
        onOpenCup = { navigator.push(CupKey) },
        onOpenSongs = { navigator.push(SongsKey) },
        onOpenSong = { navigator.push(SongKey(it)) },
        onOpenLocation = { navigator.push(LocationKey) },
    )
    locationEntries(
        onBack = { navigator.back() },
        // the map always stands on the location screen
        onOpenLocation = { navigator.back() },
        onOpenMap = { navigator.push(LocationMapKey) },
        onOpenPlace = { navigator.push(PlaceEditorKey(it)) },
        onOpenPremium = { navigator.push(PremiumKey()) },
    )
    jarEntry(
        onBack = { navigator.back() },
        onOpenPremium = { navigator.push(PremiumKey()) },
    )
    letterEntries(
        onBack = { navigator.back() },
        onOpenLetter = { navigator.push(LetterKey(it)) },
        onOpenWriter = { occasion, letterId -> navigator.push(LetterWriterKey(occasion, letterId)) },
        onOpenPremium = { navigator.push(PremiumKey()) },
    )
}

/** Pushes the screen a target names on the selected tab; Home just selects the Home tab. */
@Suppress("CyclomaticComplexMethod", "LongMethod") // a table: one entry per target
private fun TabNavigator.openTarget(
    target: OpenTarget,
    pendingOpen: PendingOpen,
) {
    when (target) {
        OpenTarget.Home -> {
            select(0)
        }

        OpenTarget.Questions -> {
            push(QuestionsKey)
        }

        is OpenTarget.Question -> {
            push(RevealKey(target.itemId))
        }

        OpenTarget.Premium -> {
            push(PremiumKey())
        }

        OpenTarget.Tonight -> {
            push(TonightKey)
        }

        OpenTarget.Feeling -> {
            select(0)
            pendingOpen.requestFeelingSheet()
        }

        OpenTarget.Us -> {
            select(TopLevelKeys.indexOf(UsKey))
        }

        OpenTarget.Settings -> {
            select(TopLevelKeys.indexOf(UsKey))
            push(SettingsKey)
        }

        is OpenTarget.Memory -> {
            select(TopLevelKeys.indexOf(MemoriesKey))
            push(MemoryKey(target.memoryId))
        }

        OpenTarget.Letters -> {
            select(TopLevelKeys.indexOf(UsKey))
            push(LettersKey)
        }

        is OpenTarget.Letter -> {
            select(TopLevelKeys.indexOf(UsKey))
            push(LettersKey)
            push(LetterKey(target.letterId))
        }

        OpenTarget.Songs -> {
            select(TopLevelKeys.indexOf(UsKey))
            push(SongsKey)
        }

        is OpenTarget.Song -> {
            select(TopLevelKeys.indexOf(UsKey))
            push(SongsKey)
            push(SongKey(target.songId))
        }

        OpenTarget.Location -> {
            select(TopLevelKeys.indexOf(UsKey))
            push(LocationKey)
        }

        OpenTarget.Map -> {
            select(TopLevelKeys.indexOf(UsKey))
            openLocation(map = true)
        }

        OpenTarget.Calendar -> {
            select(TopLevelKeys.indexOf(HomeKey))
            push(CalendarKey)
        }

        OpenTarget.Explore -> {
            select(TopLevelKeys.indexOf(ExploreKey))
        }

        is OpenTarget.Round -> {
            select(TopLevelKeys.indexOf(ExploreKey))
            push(RoundKey(target.roundId, target.promptId))
        }

        OpenTarget.Listen -> {
            openListening()
        }

        is OpenTarget.Guess -> {
            select(TopLevelKeys.indexOf(ExploreKey))
            push(GuessKey(target.roundId))
        }

        is OpenTarget.Who -> {
            select(TopLevelKeys.indexOf(ExploreKey))
            push(WhoKey)
            push(WhoRoundKey(target.roundId))
        }

        is OpenTarget.CheckIn -> {
            select(TopLevelKeys.indexOf(ExploreKey))
            push(CheckInKey(target.checkInId, target.cardId))
        }

        OpenTarget.DateIdeas -> {
            select(TopLevelKeys.indexOf(ExploreKey))
            push(DateIdeasKey(matches = true))
        }

        OpenTarget.BucketList -> {
            select(TopLevelKeys.indexOf(ExploreKey))
            push(BucketListKey)
        }

        is OpenTarget.Event -> {
            select(TopLevelKeys.indexOf(HomeKey))
            push(CalendarKey)
            push(EventKey(target.eventId, target.occurrence))
        }
    }
}

/** The visible screen for a notification target; null for screens a push never points at. */
@Suppress("CyclomaticComplexMethod") // a table: one line per screen
private fun NavKey?.toOpenTarget(): OpenTarget? =
    when (this) {
        HomeKey -> OpenTarget.Home
        QuestionsKey -> OpenTarget.Questions
        is RevealKey -> OpenTarget.Question(itemId)
        is PremiumKey -> OpenTarget.Premium
        TonightKey -> OpenTarget.Tonight
        UsKey -> OpenTarget.Us
        SettingsKey -> OpenTarget.Settings
        LettersKey -> OpenTarget.Letters
        is LetterKey -> OpenTarget.Letter(letterId)
        SongsKey -> OpenTarget.Songs
        ListenKey, ListenQueueKey -> OpenTarget.Listen
        is SongKey -> OpenTarget.Song(songId)
        CalendarKey -> OpenTarget.Calendar
        LocationKey -> OpenTarget.Location
        LocationMapKey -> OpenTarget.Map
        ExploreKey -> OpenTarget.Explore
        is RoundKey -> OpenTarget.Round(roundId, promptId)
        is GuessKey -> OpenTarget.Guess(roundId)
        is WhoRoundKey -> OpenTarget.Who(roundId)
        is CheckInKey -> OpenTarget.CheckIn(checkInId, cardId)
        is DateIdeasKey -> OpenTarget.DateIdeas
        BucketListKey -> OpenTarget.BucketList
        is EventKey -> OpenTarget.Event(eventId, occurrence)
        else -> null
    }
