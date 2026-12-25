package com.hypergrapher.flove.feature.letters

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.model.ThreadMessage
import com.hypergrapher.flove.core.model.letters.Letter
import com.hypergrapher.flove.core.model.letters.LetterBody
import com.hypergrapher.flove.core.model.letters.LetterOccasion
import com.hypergrapher.flove.core.model.letters.LetterStatus
import com.hypergrapher.flove.core.model.letters.LetterTrigger
import com.hypergrapher.flove.core.model.music.SongChoice
import com.hypergrapher.flove.core.testing.FloveDevice
import com.hypergrapher.flove.core.testing.FloveLocale
import com.hypergrapher.flove.core.testing.captureScreen
import com.hypergrapher.flove.core.testing.testSong
import com.hypergrapher.flove.core.ui.songs.LocalSongBook
import com.hypergrapher.flove.core.ui.songs.SongBook
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class LettersScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private fun shoot(
        name: String,
        device: FloveDevice,
        locale: FloveLocale,
        systemBars: Boolean = false,
        content: @androidx.compose.runtime.Composable () -> Unit,
    ) = rule.captureScreen(name, device, locale, settleMillis = SETTLE_MILLIS, systemBars = systemBars) {
        Box(Modifier.fillMaxSize().background(FloveTheme.colors.bg)) { content() }
    }

    @Test fun list_modern_en() =
        shoot("Letters_List", FloveDevice.Modern, FloveLocale.En) {
            LettersContent(listState(LettersTab.ForYou), noLettersActions())
        }

    @Test fun list_small_de() =
        shoot("Letters_List", FloveDevice.Small, FloveLocale.De) {
            LettersContent(listState(LettersTab.ForYou), noLettersActions())
        }

    @Test fun fromYou_small_de() =
        shoot("Letters_FromYou", FloveDevice.Small, FloveLocale.De) {
            LettersContent(listState(LettersTab.FromYou), noLettersActions())
        }

    @Test fun empty_modern_en() =
        shoot("Letters_Empty", FloveDevice.Modern, FloveLocale.En) {
            LettersContent(
                LettersUiState(loaded = true, myId = ME, partnerName = PARTNER, now = NOW),
                noLettersActions(),
            )
        }

    @Test fun occasionSheet_small_de() =
        shoot("Letters_OccasionSheet", FloveDevice.Small, FloveLocale.De) {
            Column(Modifier.padding(FloveTheme.spacing.screen)) {
                OccasionSheetContent(onPick = {})
            }
        }

    @Test fun writer_modern_en() =
        shoot("Letters_Writer", FloveDevice.Modern, FloveLocale.En) {
            WriterContent(
                state = WriterUiState(loading = false, occasion = LetterOccasion.Anniversary, partnerName = PARTNER),
                actions = noWriterActions(),
            )
        }

    @Test fun writer_long_small_de() =
        shoot("Letters_Writer", FloveDevice.Small, FloveLocale.De) {
            WriterContent(
                state =
                    WriterUiState(
                        loading = false,
                        occasion = LetterOccasion.Anniversary,
                        partnerName = PARTNER,
                        title = LONG_TITLE,
                        body = LONG_BODY,
                        date = LocalDate.of(2027, 10, 30),
                        timeMinutes = 18 * 60,
                        showProblems = true,
                        problems = setOf(com.hypergrapher.flove.core.model.letters.LetterProblem.PhotoNeedsPremium),
                    ),
                actions = noWriterActions(),
            )
        }

    @Test fun sealConfirm_small_de() =
        shoot("Letters_SealConfirm", FloveDevice.Small, FloveLocale.De) {
            Column(Modifier.padding(FloveTheme.spacing.screen)) {
                SealConfirmContent(partnerName = PARTNER, onConfirm = {}, onBack = {})
            }
        }

    @Test fun limit_small_de() =
        shoot("Letters_Limit", FloveDevice.Small, FloveLocale.De) {
            Column(Modifier.padding(FloveTheme.spacing.screen)) {
                LimitContent(onPremium = {}, onNotNow = {})
            }
        }

    @Test fun view_ready_modern_en() =
        shoot("LetterView_Ready", FloveDevice.Modern, FloveLocale.En) {
            LetterViewContent(viewState(READY), noViewActions())
        }

    @Test fun view_sealed_small_de() =
        shoot("LetterView_Sealed", FloveDevice.Small, FloveLocale.De) {
            LetterViewContent(viewState(DATE_WAITING), noViewActions())
        }

    @Test fun view_opened_small_de() =
        shoot("LetterView_Opened", FloveDevice.Small, FloveLocale.De) {
            LetterViewContent(
                viewState(
                    OPENED,
                    envelopeOpen = true,
                    body = LetterBody(letterId = OPENED.id, body = LONG_BODY, photoPath = null),
                    messages =
                        listOf(
                            ThreadMessage("m1", OPENED.id, PARTNER_ID, "Ich hab dich auch vermisst.", NOW),
                            ThreadMessage("m2", OPENED.id, ME, "Bis Sonntag, versprochen.", NOW),
                        ),
                ),
                noViewActions(),
            )
        }

    @Test fun view_opened_modern_en() =
        shoot("LetterView_Opened", FloveDevice.Modern, FloveLocale.En) {
            LetterViewContent(
                viewState(
                    OPENED,
                    envelopeOpen = true,
                    body =
                        LetterBody(
                            letterId = OPENED.id,
                            body = "A short one, just so you know I'm thinking of you.",
                            photoPath = null,
                        ),
                ),
                noViewActions(),
            )
        }

    // Review M12 H1/M5: with system bars the sticky Seal button and the list button end above the navigation bar.
    @Test fun writer_systemBars_small_de() =
        shoot("Letters_Writer_Bars", FloveDevice.Small, FloveLocale.De, systemBars = true) {
            WriterContent(
                state =
                    WriterUiState(
                        loading = false,
                        occasion = LetterOccasion.Anniversary,
                        partnerName = PARTNER,
                        title = LONG_TITLE,
                        body = LONG_BODY,
                        date = LocalDate.of(2027, 10, 30),
                        timeMinutes = 18 * 60,
                    ),
                actions = noWriterActions(),
            )
        }

    @Test fun writer_systemBars_modern_en() =
        shoot("Letters_Writer_Bars", FloveDevice.Modern, FloveLocale.En, systemBars = true) {
            WriterContent(
                state = WriterUiState(loading = false, occasion = LetterOccasion.Anniversary, partnerName = PARTNER),
                actions = noWriterActions(),
            )
        }

    @Test fun list_systemBars_small_de() =
        shoot("Letters_List_Bars", FloveDevice.Small, FloveLocale.De, systemBars = true) {
            LettersContent(listState(LettersTab.FromYou), noLettersActions())
        }

    // Review M12 H4: the sender sees their own letters as delivered or opened, never as "Ready to open".
    @Test fun view_sender_modern_en() =
        shoot("LetterView_Sender", FloveDevice.Modern, FloveLocale.En, systemBars = true) {
            LetterViewContent(
                viewState(
                    SENT_DELIVERED,
                    envelopeOpen = true,
                    body =
                        LetterBody(
                            letterId = SENT_DELIVERED.id,
                            body = "Just a little something.",
                            photoPath = null,
                        ),
                ),
                noViewActions(),
            )
        }

    // M21C: a song sealed with the letter, and on the opened one
    private val sunday = testSong("sunday", "Second Sunday", "Northlight")

    @Composable
    private fun WithSong(content: @Composable () -> Unit) =
        CompositionLocalProvider(LocalSongBook provides SongBook(mapOf(sunday.id to sunday)), content = content)

    @Composable
    private fun WriterWithSong() =
        WithSong {
            WriterContent(
                state =
                    WriterUiState(
                        loading = false,
                        occasion = LetterOccasion.CantSleep,
                        partnerName = PARTNER,
                        title = "Close your eyes",
                        body = "Put the phone on your chest and let this one play.",
                        song = SongChoice(was = sunday.id),
                    ),
                actions = noWriterActions(),
            )
        }

    @Test fun writer_song_modern_en() =
        shoot(
            "Letters_Writer_Song",
            FloveDevice.Modern,
            FloveLocale.En,
        ) { WriterWithSong() }

    @Test fun writer_song_small_de() =
        shoot(
            "Letters_Writer_Song",
            FloveDevice.Small,
            FloveLocale.De,
        ) { WriterWithSong() }

    @Composable
    private fun OpenedWithSong() =
        WithSong {
            val text = "Put the phone on your chest and let this one play."
            LetterViewContent(
                viewState(OPENED, envelopeOpen = true, body = LetterBody(OPENED.id, text, null, songId = sunday.id)),
                noViewActions(),
            )
        }

    @Test fun view_song_modern_en() = shoot("LetterView_Song", FloveDevice.Modern, FloveLocale.En) { OpenedWithSong() }

    @Test fun view_song_small_de() = shoot("LetterView_Song", FloveDevice.Small, FloveLocale.De) { OpenedWithSong() }

    private fun listState(tab: LettersTab) =
        LettersUiState(
            loaded = true,
            myId = ME,
            partnerName = PARTNER,
            tab = tab,
            forYou = listOf(READY, DATE_WAITING, MOOD_WAITING, OPENED),
            fromYou = listOf(DRAFT, SENT_SEALED, SENT_DELIVERED, SENT_OPENED),
            now = NOW,
        )

    private fun viewState(
        letter: Letter,
        envelopeOpen: Boolean = false,
        body: LetterBody? = null,
        messages: List<ThreadMessage> = emptyList(),
    ) = LetterViewUiState(
        loaded = true,
        letter = letter,
        myId = ME,
        partnerName = PARTNER,
        envelopeOpen = envelopeOpen,
        body = body,
        messages = messages,
        draft = "",
        now = NOW,
    )

    private fun noLettersActions() = LettersActions(onBack = {}, onTab = {}, onWrite = {}, onOpenLetter = {})

    private fun noWriterActions() =
        WriterActions(
            onBack = {},
            onTitle = {},
            onBody = {},
            onDate = {},
            onTime = {},
            onPickPhoto = {},
            onRemovePhoto = {},
            onOpenPremium = {},
            onSeal = {},
            onConfirmSeal = {},
            onConfirmDismiss = {},
            onLimitDismiss = {},
        )

    private fun noViewActions() = LetterViewActions(onBack = {}, onOpen = {}, onDraft = {}, onSend = {}, onRetry = {})

    private companion object {
        const val ME = "me"
        const val PARTNER = "Deniz"
        const val PARTNER_ID = "partner"
        val NOW: Instant = Instant.parse("2026-12-21T10:00:00Z")

        val READY =
            Letter(
                id = "ready",
                fromUser = PARTNER_ID,
                toUser = ME,
                title = "Für die Nächte, in denen du nicht schlafen kannst",
                occasion = LetterOccasion.CantSleep,
                trigger = LetterTrigger.Mood,
                openAt = null,
                triggerMoods = listOf("sleep"),
                status = LetterStatus.Delivered,
                sealedAt = Instant.parse("2026-12-14T09:00:00Z"),
                deliveredAt = Instant.parse("2026-12-20T22:00:00Z"),
                openedAt = null,
                createdAt = Instant.parse("2026-12-14T08:00:00Z"),
            )
        val DATE_WAITING =
            Letter(
                id = "anniversary",
                fromUser = PARTNER_ID,
                toUser = ME,
                title = "Open on our anniversary",
                occasion = LetterOccasion.Anniversary,
                trigger = LetterTrigger.Date,
                openAt = Instant.parse("2027-10-30T18:00:00Z"),
                triggerMoods = emptyList(),
                status = LetterStatus.Sealed,
                sealedAt = Instant.parse("2026-12-14T09:00:00Z"),
                deliveredAt = null,
                openedAt = null,
                createdAt = Instant.parse("2026-12-14T08:00:00Z"),
            )
        val MOOD_WAITING =
            Letter(
                id = "miss",
                fromUser = PARTNER_ID,
                toUser = ME,
                title = "Open when you miss me",
                occasion = LetterOccasion.MissMe,
                trigger = LetterTrigger.Mood,
                openAt = null,
                triggerMoods = listOf("apart"),
                status = LetterStatus.Sealed,
                sealedAt = Instant.parse("2026-12-15T09:00:00Z"),
                deliveredAt = null,
                openedAt = null,
                createdAt = Instant.parse("2026-12-15T08:00:00Z"),
            )
        val OPENED =
            Letter(
                id = "opened",
                fromUser = PARTNER_ID,
                toUser = ME,
                title = "Open when you had a bad day",
                occasion = LetterOccasion.FeelSad,
                trigger = LetterTrigger.Mood,
                openAt = null,
                triggerMoods = listOf("sad"),
                status = LetterStatus.Opened,
                sealedAt = Instant.parse("2026-12-01T09:00:00Z"),
                deliveredAt = Instant.parse("2026-12-02T18:00:00Z"),
                openedAt = Instant.parse("2026-12-02T18:30:00Z"),
                createdAt = Instant.parse("2026-12-01T08:00:00Z"),
            )
        val SENT_SEALED =
            Letter(
                id = "sent",
                fromUser = ME,
                toUser = PARTNER_ID,
                title = "Open when I miss you",
                occasion = LetterOccasion.MissMe,
                trigger = LetterTrigger.Mood,
                openAt = null,
                triggerMoods = listOf("apart"),
                status = LetterStatus.Sealed,
                sealedAt = Instant.parse("2026-12-18T09:00:00Z"),
                deliveredAt = null,
                openedAt = null,
                createdAt = Instant.parse("2026-12-18T08:00:00Z"),
            )
        val SENT_DELIVERED =
            SENT_SEALED.copy(
                id = "sent-delivered",
                title = "Open whenever you want",
                occasion = LetterOccasion.Anytime,
                trigger = LetterTrigger.Anytime,
                triggerMoods = emptyList(),
                status = LetterStatus.Delivered,
                deliveredAt = Instant.parse("2026-12-20T09:00:00Z"),
            )
        val SENT_OPENED =
            SENT_DELIVERED.copy(
                id = "sent-opened",
                title = "Open when you miss me",
                status = LetterStatus.Opened,
                openedAt = Instant.parse("2026-12-20T21:00:00Z"),
            )
        val DRAFT =
            Letter(
                id = "draft",
                fromUser = ME,
                toUser = PARTNER_ID,
                title = "Open on the day we met",
                occasion = LetterOccasion.Date,
                trigger = LetterTrigger.Date,
                openAt = null,
                triggerMoods = emptyList(),
                status = LetterStatus.Draft,
                sealedAt = null,
                deliveredAt = null,
                openedAt = null,
                createdAt = Instant.parse("2026-12-19T08:00:00Z"),
            )

        const val LONG_TITLE = "Für den Tag, an dem du wieder über meine schlechten Witze lachst und ich dir glaube"
        const val LONG_BODY =
            "Ich wollte dir das schon lange sagen, aber irgendwie kommt es nie an den richtigen Abend. " +
                "Also sage ich es jetzt, mitten in einem ganz normalen Dienstag: " +
                "Du machst mich jeden Tag ein bisschen " +
                "besser, nicht weil du etwas musst, sondern weil du so bist, wie du bist. Wenn du das liest, bist du " +
                "vielleicht gerade müde oder traurig oder einfach nur auf dem Weg nach Hause. " +
                "Dann denk daran, dass ich " +
                "dich liebe, auch wenn ich es dir nicht jeden Tag sage."
    }
}

/** Letters decode in the background; this is how long the tests let them load. */
private const val SETTLE_MILLIS = 1500L
