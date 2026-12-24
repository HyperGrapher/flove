@file:Suppress("MagicNumber", "LongParameterList")

package com.hypergrapher.flove.core.testing.film

import com.hypergrapher.flove.core.model.AvatarLink
import com.hypergrapher.flove.core.model.games.GameAnswer
import com.hypergrapher.flove.core.model.games.GamePeople
import com.hypergrapher.flove.core.model.games.GameRound
import com.hypergrapher.flove.core.model.games.GameSummary
import com.hypergrapher.flove.core.model.games.GameValue
import com.hypergrapher.flove.core.model.games.LearnedItem
import com.hypergrapher.flove.core.model.games.PromptBody
import com.hypergrapher.flove.core.model.games.PromptOption
import com.hypergrapher.flove.core.model.games.ResultItem
import com.hypergrapher.flove.core.model.games.RoundBody
import com.hypergrapher.flove.core.model.games.RoundCard
import com.hypergrapher.flove.core.model.games.RoundPrompt
import com.hypergrapher.flove.core.model.games.SyncCount
import com.hypergrapher.flove.core.testing.GameFixtures
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** A couple that has played for a while, for the recorded takes. */
object FilmGames {
    const val ME = "Burak"
    const val PARTNER = "Susi"
    val now: Instant = Instant.parse("2026-12-24T17:41:00Z")
    val myAvatar = AvatarLink(filmPhoto(1, 600, 600), "https://film.test/1")
    val partnerAvatar = AvatarLink(filmPhoto(2, 600, 600), "https://film.test/2")
    val people =
        GamePeople(
            "me",
            "partner",
            ME,
            PARTNER,
            myAvatar,
            partnerAvatar,
            partnerZone = ZoneId.of("Europe/Berlin"),
            today = LocalDate.of(2026, 12, 24),
        )

    private fun options(vararg all: Triple<String, String, String>) = all.map { (k, i, t) -> PromptOption(k, t, i) }

    private fun self(value: GameValue) = mapOf("self" to GameAnswer(value))

    private fun know(
        id: String,
        area: String,
        self: String,
        guess: String,
        options: List<PromptOption>,
        mine: Pair<String, String>,
        theirs: Pair<String, String>,
        hint: String? = null,
    ) = RoundPrompt(
        id,
        area = area,
        body = PromptBody(self = self, guess = guess, hint = hint, options = options),
        open = true,
        partnerDone = true,
        mine =
            mapOf(
                "self" to GameAnswer(GameValue(option = mine.first)),
                "guess" to GameAnswer(GameValue(option = mine.second)),
            ),
        theirs =
            mapOf(
                "self" to GameAnswer(GameValue(option = theirs.first)),
                "guess" to GameAnswer(GameValue(option = theirs.second)),
            ),
    )

    private val appliance =
        know(
            "k2",
            "fun_play",
            "If you were a kitchen appliance, you'd be…",
            "If {partner} were a kitchen appliance, {partner} would be…",
            options(
                Triple("coffee", "coffee", "The coffee machine: runs everything"),
                Triple("toaster", "sandwich", "The toaster: warm and simple"),
                Triple("blender", "tornado", "The blender: a bit of chaos"),
                Triple("fridge", "refrigerator", "The fridge: calm, always there"),
            ),
            "toaster" to "blender",
            "coffee" to "toaster",
            "Which appliance would you pick for me, and why?",
        )

    private val knowPrompts =
        listOf(
            know(
                "k1",
                "love_map",
                "Your free Saturday, no plans. By noon you are…",
                "{partner}'s free Saturday, no plans. By noon {partner} is…",
                options(
                    Triple("still_in_bed", "bed", "Still in bed, proudly"),
                    Triple("exploring", "compass", "Out exploring"),
                    Triple("project", "hammer", "Deep in a project"),
                    Triple("planning_us", "calendar-heart", "Making plans for us"),
                ),
                "project" to "exploring",
                "exploring" to "project",
            ),
            appliance,
            know(
                "k3",
                "love_map",
                "Your go-to comfort food after a long week?",
                "{partner}'s go-to comfort food after a long week?",
                options(
                    Triple("soup", "soup", "A warm bowl of soup"),
                    Triple("pizza", "pizza", "Pizza, always"),
                    Triple("sweet", "ice-cream-cone", "Something sweet"),
                    Triple("home", "house", "Whatever tastes like home"),
                ),
                "home" to "sweet",
                "sweet" to "home",
            ),
            know(
                "k4",
                "fun_play",
                "Your karaoke move?",
                "{partner}'s karaoke move?",
                options(
                    Triple("ballad", "mic-vocal", "A big power ballad"),
                    Triple("pop", "disc-3", "A 2000s pop hit"),
                    Triple("first_language", "languages", "A song in my first language"),
                    Triple("drinks", "wine", "Holding everyone's drinks"),
                ),
                "drinks" to "pop",
                "ballad" to "drinks",
            ),
            know(
                "k5",
                "everyday_life",
                "What do you do first when you get home?",
                "What does {partner} do first when getting home?",
                options(
                    Triple("shoes_music", "music", "Shoes off, music on"),
                    Triple("kitchen", "utensils", "Straight to the kitchen"),
                    Triple("couch", "sofa", "Couch, just for a minute"),
                    Triple("message", "message-circle-heart", "Message someone I love"),
                ),
                "message" to "shoes_music",
                "shoes_music" to "message",
            ),
            know(
                "k6",
                "love_map",
                "Your perfect rainy-day plan?",
                "{partner}'s perfect rainy-day plan?",
                options(
                    Triple("films", "film", "Films and blankets"),
                    Triple("book", "book-open", "A book and a hot drink"),
                    Triple("bake", "cookie", "Baking something"),
                    Triple("out", "umbrella", "Going out anyway"),
                ),
                "films" to "films",
                "films" to "films",
            ),
            know(
                "k7",
                "love_map",
                "Which everyday superpower would you pick?",
                "Which everyday superpower would {partner} pick?",
                options(
                    Triple("never_late", "clock", "Never running late"),
                    Triple("instant_sleep", "moon", "Falling asleep instantly"),
                    Triple("languages", "languages", "Speaking every language"),
                    Triple("teleport", "zap", "Teleporting home"),
                ),
                "teleport" to "languages",
                "teleport" to "teleport",
            ),
            know(
                "k8",
                "fondness",
                "Which small compliment makes your day?",
                "Which small compliment makes {partner}'s day?",
                options(
                    Triple("laugh", "laugh", "You have a great laugh"),
                    Triple("look", "sparkles", "You look great today"),
                    Triple("idea", "lightbulb", "That was a smart idea"),
                    Triple("kind", "heart", "You're so kind"),
                ),
                "idea" to "laugh",
                "laugh" to "idea",
            ),
        )

    private fun learned(
        id: String,
        about: String,
        option: String,
    ) = LearnedItem(id, about, GameValue(option = option))

    private fun complete(
        card: RoundCard,
        prompts: List<RoundPrompt>,
        summary: GameSummary,
        areas: Map<String, SyncCount>? = null,
    ) = GameRound(
        card.copy(
            size = prompts.size,
            status = "complete",
            myDone = prompts.size,
            partnerDone = prompts.size,
            myFinishedAt = Instant.parse("2026-12-24T16:20:00Z"),
            partnerFinishedAt = Instant.parse("2026-12-24T17:30:00Z"),
            completedAt = Instant.parse("2026-12-24T17:30:00Z"),
            summary = summary,
        ),
        RoundBody(prompts, GameFixtures.decks.first { it.key == card.deck }.copy(fresh = 10, seen = 8), areas),
    )

    val knowMe =
        complete(
            GameFixtures.round("r1", "know_me", "little-things", "Little Things", 8),
            knowPrompts,
            GameSummary(
                13,
                16,
                new = 3,
                learned =
                    listOf(
                        learned("k2", "partner", "coffee"),
                        learned("k4", "partner", "ballad"),
                        learned("k7", "partner", "teleport"),
                    ),
                items = knowPrompts.map { ResultItem(it.id, if (it.id in setOf("k2", "k4", "k7")) "new" else "same") },
            ),
            mapOf("love_map" to SyncCount(7, 8), "fun_play" to SyncCount(2, 4), "everyday_life" to SyncCount(2, 2)),
        )

    private fun pair(
        id: String,
        area: String,
        self: String,
        first: PromptOption,
        second: PromptOption,
        mine: String,
        theirs: String,
    ) = RoundPrompt(
        id,
        area = area,
        body = PromptBody(self = self, options = listOf(first, second)),
        open = true,
        partnerDone = true,
        mine = self(GameValue(option = mine)),
        theirs = self(GameValue(option = theirs)),
    )

    val thisOrThat =
        complete(
            GameFixtures.round("r4", "this_or_that", "tiny-debates", "Tiny Debates", 4),
            listOf(
                pair(
                    "t1",
                    "fun_play",
                    "Best light of the day:",
                    PromptOption("sunrise", "Sunrise", "sunrise"),
                    PromptOption("sunset", "Sunset", "sunset"),
                    "sunset",
                    "sunset",
                ),
                pair(
                    "t2",
                    "novelty",
                    "Getaway:",
                    PromptOption("mountains", "Mountains", "mountain"),
                    PromptOption("sea", "Sea", "waves"),
                    "sea",
                    "mountains",
                ),
                pair(
                    "t3",
                    "novelty",
                    "Holidays:",
                    PromptOption("planned", "Planned to the hour", "list-checks"),
                    PromptOption("just_go", "Book a flight and see", "plane"),
                    "just_go",
                    "planned",
                ),
                pair(
                    "t4",
                    "novelty",
                    "Date night:",
                    PromptOption("surprise", "A surprise", "gift"),
                    PromptOption("planned", "Planned together", "calendar-heart"),
                    "surprise",
                    "surprise",
                ),
            ),
            GameSummary(2, 4, debates = 2),
        )

    private fun likely(
        id: String,
        text: String,
        mine: String,
        theirs: String,
    ) = RoundPrompt(
        id,
        kind = "who",
        area = "fun_play",
        body = PromptBody(self = text),
        open = true,
        partnerDone = true,
        mine = self(GameValue(who = mine)),
        theirs = self(GameValue(who = theirs)),
    )

    val mostLikely =
        complete(
            GameFixtures.round("r2", "most_likely", "sweet-and-silly", "Sweet and Silly", 4),
            listOf(
                likely("m1", "…plan a surprise and accidentally spoil it", "me", "me"),
                likely("m2", "…start a dance party in the kitchen", "both", "both"),
                likely("m3", "…fall asleep during a film", "me", "partner"),
                likely("m4", "…go in for a hug first", "partner", "me"),
            ),
            GameSummary(3, 4, bothMe = 1, differ = 1),
        )

    private fun line(
        id: String,
        area: String,
        body: PromptBody,
        mine: Int,
        theirs: Int,
    ) = RoundPrompt(
        id,
        kind = "scale",
        depth = 2,
        area = area,
        body = body,
        open = true,
        partnerDone = true,
        mine = self(GameValue(n = mine)),
        theirs = self(GameValue(n = theirs)),
    )

    val samePage =
        complete(
            GameFixtures.round("s1", "same_page", "map-future", "Map of Our Future", 3),
            listOf(
                line(
                    "s1",
                    "distance",
                    PromptBody(
                        self = "While we live apart, how often should we see each other?",
                        low = "When it fits",
                        high = "As often as we can",
                        hint = "What makes a visit feel worth the trip?",
                    ),
                    5,
                    5,
                ),
                line(
                    "s2",
                    "shared_dreams",
                    PromptBody(self = "Where we live someday:", low = "City buzz", high = "Quiet nature"),
                    4,
                    3,
                ),
                line(
                    "s3",
                    "novelty",
                    PromptBody(self = "Holidays:", low = "Our favourite place again", high = "Somewhere new"),
                    4,
                    5,
                ),
            ),
            GameSummary(3, 3, items = listOf("s1", "s2", "s3").map { ResultItem(it, "aligned") }),
        )

    private fun wish(
        id: String,
        text: String,
        icon: String,
        area: String,
    ) = RoundPrompt(
        id,
        kind = "consent",
        area = area,
        body = PromptBody(self = text, icon = icon),
        open = true,
        partnerDone = true,
        mine = self(GameValue(consent = "yes")),
        theirs = self(GameValue(consent = "yes")),
    )

    val wishList =
        complete(
            GameFixtures.round("w1", "wish_list", "closer-with-care", "Closer, With Care", 3),
            listOf(
                wish("w1", "A long hug when we meet, before anything else", "heart-handshake", "affection"),
                wish("w2", "Learning ten words of each other's language", "languages", "novelty"),
                wish("w3", "Watching the sunset at the same time from wherever we are", "sunset", "distance"),
            ),
            GameSummary(3, 3, items = listOf("w1", "w2", "w3").map { ResultItem(it, "both") }),
        )

    /** The same round while I still play it: my first [mine] cards have an answer, the partner's side is sealed. */
    fun inPlay(
        round: GameRound,
        mine: Int,
        partnerDone: Int = round.prompts.size,
    ) = GameFixtures.inPlay(round, mine, partnerDone)
}
