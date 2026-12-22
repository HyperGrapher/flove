package com.hypergrapher.flove.core.testing

import com.hypergrapher.flove.core.model.games.DeckPrompt
import com.hypergrapher.flove.core.model.games.DeckPrompts
import com.hypergrapher.flove.core.model.games.ExploreState
import com.hypergrapher.flove.core.model.games.GameAnswer
import com.hypergrapher.flove.core.model.games.GameDeck
import com.hypergrapher.flove.core.model.games.GamePeople
import com.hypergrapher.flove.core.model.games.GameRound
import com.hypergrapher.flove.core.model.games.GameStory
import com.hypergrapher.flove.core.model.games.GameSummary
import com.hypergrapher.flove.core.model.games.GameTypeInfo
import com.hypergrapher.flove.core.model.games.GameValue
import com.hypergrapher.flove.core.model.games.LearnedItem
import com.hypergrapher.flove.core.model.games.PromptBody
import com.hypergrapher.flove.core.model.games.PromptOption
import com.hypergrapher.flove.core.model.games.ResultItem
import com.hypergrapher.flove.core.model.games.RoundBody
import com.hypergrapher.flove.core.model.games.RoundCard
import com.hypergrapher.flove.core.model.games.RoundPrompt
import com.hypergrapher.flove.core.model.games.SyncCount
import com.hypergrapher.flove.core.model.games.TrendPoint
import java.time.Instant
import java.time.ZoneId

/** Explore as the server returns it for a new couple, and for one that has played for two months. */
@Suppress("TooManyFunctions")
object GameFixtures {
    val now: Instant = Instant.parse("2026-12-20T08:41:00Z")
    val people = GamePeople("me", "partner", "Ada", "Deniz", partnerZone = ZoneId.of("Europe/Istanbul"))

    private fun at(text: String) = Instant.parse(text)

    val types =
        listOf(
            GameTypeInfo("know_me", 8, liveOk = true),
            GameTypeInfo("this_or_that", 12, liveOk = true),
            GameTypeInfo("most_likely", 10, liveOk = true),
            GameTypeInfo("deep_talk", 6, liveOk = true),
            GameTypeInfo("same_page", 8, liveOk = true),
            GameTypeInfo("wish_list", 12, liveOk = false),
            GameTypeInfo("grow_together", 8, liveOk = false),
        )

    private fun deck(
        key: String,
        type: String,
        title: String,
        text: String,
        art: String,
        premium: Boolean = false,
        depths: IntRange = 1..1,
    ) = GameDeck(
        key = key,
        typeKey = type,
        title = title,
        description = text,
        premium = premium,
        art = art,
        total = 18,
        eligible = 18,
        fresh = 18,
        minDepth = depths.first,
        maxDepth = depths.last,
    )

    val decks =
        listOf(
            deck(
                "little-things",
                "know_me",
                "Little Things",
                "Everyday habits, comfort and funny self-knowledge",
                "deck-little-things",
            ),
            deck(
                "inner-weather",
                "know_me",
                "Inner Weather",
                "Stress signs, recharging, and how you like support",
                "deck-inner-weather",
                true,
                2..2,
            ),
            deck(
                "tiny-debates",
                "this_or_that",
                "Tiny Debates",
                "Harmless preferences that make you laugh",
                "deck-tiny-debates",
            ),
            deck(
                "would-you-rather-us",
                "this_or_that",
                "Would You Rather: Us",
                "Dreamy and absurd choices about your life together",
                "deck-wyr-us",
                true,
                1..2,
            ),
            deck("sweet-and-silly", "most_likely", "Sweet and Silly", "Silly and sweet traits", "deck-sweet-and-silly"),
            deck(
                "us-in-the-wild",
                "most_likely",
                "Us in the Wild",
                "Travel, parties, family dinners and small emergencies",
                "deck-us-in-the-wild",
                true,
            ),
            deck(
                "warm-up-to-real",
                "deep_talk",
                "Warm-up to Real",
                "Childhood, small joys, and what you notice in each other",
                "deck-warm-up-to-real",
                depths =
                    1..3,
            ),
            deck(
                "after-midnight",
                "deep_talk",
                "After Midnight",
                "Dreams, fears you outgrew, being a team",
                "deck-after-midnight",
                true,
                2..3,
            ),
            deck(
                "map-future",
                "same_page",
                "Map of Our Future",
                "Where, how and what next",
                "deck-map-future",
                depths = 2..2,
            ),
            deck(
                "what-we-value",
                "same_page",
                "What We Value",
                "Money, home, family and what matters most",
                "deck-what-we-value",
                true,
                2..3,
            ),
            deck(
                "closer-with-care",
                "wish_list",
                "Closer, With Care",
                "Small wishes for affection and time",
                "deck-closer-with-care",
            ),
            deck(
                "little-adventures",
                "wish_list",
                "Little Adventures",
                "Small new things to try together, near or far",
                "deck-little-adventures",
                true,
            ),
            deck(
                "how-are-we-doing",
                "grow_together",
                "How Are We Doing",
                "Monthly strengths and one thing to grow",
                "deck-how-are-we-doing",
                depths = 2..2,
            ).copy(flow = "checkup", total = 8, eligible = 8, fresh = 8),
            deck(
                "repair-kit",
                "grow_together",
                "Repair Kit",
                "How we argue, and how we find back",
                "deck-repair-kit",
                true,
                2..2,
            ),
        )

    val newCouple = ExploreState(types = types, decks = decks)

    fun round(
        id: String,
        type: String,
        deck: String,
        title: String,
        size: Int,
    ) = RoundCard(id, type, deck, title, size = size, createdAt = at("2026-12-19T18:00:00Z"))

    private fun strip(text: String) = text.mapIndexed { i, c -> ResultItem("p$i", if (c == '1') "same" else "debate") }

    val finished =
        listOf(
            round("r1", "know_me", "little-things", "Little Things", 8).copy(
                status = "complete",
                completedAt = at("2026-12-18T21:10:00Z"),
                summary = GameSummary(11, 16, new = 5, items = strip("11011011")),
            ),
            round("r2", "most_likely", "sweet-and-silly", "Sweet and Silly", 10).copy(
                status = "complete",
                completedAt = at("2026-12-16T20:00:00Z"),
                summary = GameSummary(7, 10, bothMe = 2, items = strip("1110110110")),
            ),
            round("r3", "deep_talk", "warm-up-to-real", "Warm-up to Real", 6).copy(
                status = "complete",
                completedAt = at("2026-12-14T21:30:00Z"),
                summary = GameSummary(6, 6, items = strip("111111")),
                threads = 4,
            ),
            round("r4", "this_or_that", "tiny-debates", "Tiny Debates", 12).copy(
                status = "complete",
                completedAt = at("2026-11-27T19:00:00Z"),
                summary = GameSummary(8, 12, debates = 4, items = strip("110111010110")),
            ),
            round("r5", "know_me", "little-things", "Little Things", 8).copy(
                status = "complete",
                completedAt = at("2026-11-22T19:00:00Z"),
                summary = GameSummary(9, 16, new = 7, items = strip("10110101")),
            ),
        )

    val open =
        listOf(
            round("o1", "know_me", "little-things", "Little Things", 8).copy(
                myDone = 3,
                partnerDone = 8,
                partnerFinishedAt = now,
            ),
            round("o2", "most_likely", "sweet-and-silly", "Sweet and Silly", 10).copy(
                myDone = 10,
                partnerDone = 2,
                myFinishedAt = now,
            ),
            round("o3", "deep_talk", "warm-up-to-real", "Warm-up to Real", 6).copy(myDone = 3, partnerDone = 4),
        )

    val story =
        GameStory(
            rounds = 12,
            learned = 18,
            wishes = 3,
            reactions = 96,
            trend =
                listOf(7, 8, 10, 9, 11, 13).mapIndexed {
                    i,
                    n,
                    ->
                    TrendPoint(at("2026-1${i / 2}-0${i + 2}T19:00:00Z"), n, 16)
                },
        )

    /** Two months in: rounds in play, one to reveal, half-seen decks. */
    val playing =
        ExploreState(
            types = types,
            decks =
                decks.map {
                    when (it.key) {
                        "little-things" -> it.copy(seen = 8, fresh = 10, openRound = "o1", lastPlayedAt = now)
                        "tiny-debates" -> it.copy(seen = 12, fresh = 6, newSinceLast = 4, lastPlayedAt = now)
                        "sweet-and-silly" -> it.copy(seen = 10, fresh = 8, openRound = "o2", lastPlayedAt = now)
                        "warm-up-to-real" -> it.copy(seen = 6, fresh = 12, openRound = "o3", lastPlayedAt = now)
                        else -> it
                    }
                },
            open = open,
            reveal =
                listOf(
                    round(
                        "d1",
                        "this_or_that",
                        "tiny-debates",
                        "Tiny Debates",
                        12,
                    ).copy(status = "complete", completedAt = now),
                ),
            recent = finished.take(3),
            story = story,
        )

    val deckPrompts =
        DeckPrompts(
            deck = playing.decks.first(),
            seen =
                listOf(
                    DeckPrompt("Your free Saturday, no plans. By noon you are…"),
                    DeckPrompt("If you were a kitchen appliance you'd be…"),
                    DeckPrompt("Your go-to comfort food after a long week?", 2),
                ),
            teasers =
                listOf(
                    DeckPrompt("Your karaoke move?"),
                    DeckPrompt("What do you do first when you get home?"),
                    DeckPrompt("How much do you secretly enjoy getting lost in a new city?", 2),
                ),
            remaining = 7,
        )

    // --- Rounds

    internal fun option(
        key: String,
        label: String,
        icon: String,
    ) = PromptOption(key, label, icon)

    private val saturday =
        PromptBody(
            self = "Your free Saturday, no plans. By noon you are…",
            guess = "{partner}'s free Saturday, no plans. By noon {partner} is…",
            hint = "What did a perfect lazy day look like when you were a kid?",
            options =
                listOf(
                    option("bed", "Still in bed, proudly", "bed"),
                    option("out", "Out exploring", "compass"),
                    option("project", "Deep in a project", "hammer"),
                    option("us", "Making plans for us", "calendar-heart"),
                ),
        )
    private val lost =
        PromptBody(
            self = "How much do you secretly enjoy getting lost in a new city?",
            guess = "How much does {partner} secretly enjoy getting lost in a new city?",
        )
    private val appliance =
        PromptBody(
            self = "If you were a kitchen appliance you'd be…",
            guess = "If {partner} were a kitchen appliance they'd be…",
            hint = "Ask why. The reason is usually better than the answer.",
            options =
                listOf(
                    option("coffee", "The coffee machine: runs everything", "coffee"),
                    option("toaster", "The toaster: warm and simple", "sandwich"),
                    option("blender", "The blender: a bit of chaos", "tornado"),
                    option("fridge", "The fridge: always open", "refrigerator"),
                ),
        )
    private val karaoke =
        PromptBody(
            self = "Your karaoke move?",
            guess = "{partner}'s karaoke move?",
            options =
                listOf(
                    option("pop", "A 2000s pop hit", "disc-3"),
                    option("ballad", "A power ballad", "mic-vocal"),
                    option("drinks", "Holding the drinks", "wine"),
                ),
        )

    private fun picks(
        self: String,
        guess: String,
    ) = mapOf("self" to GameAnswer(GameValue(option = self)), "guess" to GameAnswer(GameValue(option = guess)))

    private fun hearts(
        self: Int,
        guess: Int,
    ) = mapOf("self" to GameAnswer(GameValue(n = self)), "guess" to GameAnswer(GameValue(n = guess)))

    internal fun prompt(
        id: String,
        body: PromptBody,
        mine: Map<String, GameAnswer>,
        theirs: Map<String, GameAnswer>,
        kind: String = "choice",
        area: String = "fun_play",
        depth: Int = 1,
    ) = RoundPrompt(
        id,
        kind = kind,
        depth = depth,
        area = area,
        body = body,
        open = true,
        partnerDone = true,
        mine = mine,
        theirs = theirs,
    )

    internal fun complete(
        card: RoundCard,
        prompts: List<RoundPrompt>,
        summary: GameSummary,
        areaSync: Map<String, SyncCount>? = null,
    ) = GameRound(
        card.copy(
            size = prompts.size,
            status = "complete",
            myDone = prompts.size,
            partnerDone = prompts.size,
            myFinishedAt = at("2026-12-17T21:10:00Z"),
            partnerFinishedAt = at("2026-12-18T05:30:00Z"),
            completedAt = at("2026-12-18T05:30:00Z"),
            summary = summary,
        ),
        RoundBody(prompts, decks.first { it.key == card.deck }.copy(fresh = 10, seen = 8), areaSync),
    )

    /** In sync both ways, something new, so close, and one way. */
    val knowMe =
        complete(
            round("r1", "know_me", "little-things", "Little Things", 4),
            listOf(
                prompt(
                    "k1",
                    saturday,
                    picks("out", "project"),
                    picks("project", "out"),
                    area = "love_map",
                ).copy(myReaction = "love", partnerReaction = "laugh"),
                prompt("k2", appliance, picks("toaster", "blender"), picks("coffee", "fridge")).copy(messages = 3),
                prompt("k3", lost, hearts(2, 3), hearts(4, 4), "scale", "novelty"),
                prompt("k4", karaoke, picks("drinks", "pop"), picks("pop", "ballad")),
            ),
            GameSummary(
                4,
                8,
                new = 4,
                learned =
                    listOf(
                        LearnedItem("k2", "partner", GameValue(option = "coffee")),
                        LearnedItem("k2", "me", GameValue(option = "toaster")),
                        LearnedItem("k4", "me", GameValue(option = "drinks")),
                    ),
            ),
            mapOf("fun_play" to SyncCount(7, 10), "love_map" to SyncCount(5, 6), "novelty" to SyncCount(2, 4)),
        )

    private fun pair(
        id: String,
        first: PromptOption,
        second: PromptOption,
        mine: String,
        theirs: String,
    ) = prompt(
        id,
        PromptBody(options = listOf(first, second)),
        mapOf("self" to GameAnswer(GameValue(option = mine))),
        mapOf("self" to GameAnswer(GameValue(option = theirs))),
    )

    val thisOrThat =
        complete(
            round("r4", "this_or_that", "tiny-debates", "Tiny Debates", 4),
            listOf(
                pair("t1", option("rise", "Sunrise", "sunrise"), option("set", "Sunset", "sunset"), "rise", "set"),
                pair("t2", option("sea", "Sea", "waves"), option("peak", "Mountains", "mountain"), "sea", "sea"),
                pair(
                    "t3",
                    option("plan", "Plan the trip to the hour", "list-checks"),
                    option("go", "Book a flight and see", "plane"),
                    "plan",
                    "go",
                ),
                pair(
                    "t4",
                    option("voice", "Voice notes", "mic"),
                    option("text", "Long texts", "message-circle"),
                    "voice",
                    "voice",
                ),
            ),
            GameSummary(2, 4, debates = 2),
        )

    private fun trait(
        id: String,
        text: String,
        mine: String,
        theirs: String,
    ) = prompt(
        id,
        PromptBody(self = text),
        mapOf("self" to GameAnswer(GameValue(who = mine))),
        mapOf("self" to GameAnswer(GameValue(who = theirs))),
        "who",
    )

    val mostLikely =
        complete(
            round("r2", "most_likely", "sweet-and-silly", "Sweet and Silly", 5),
            listOf(
                trait("m1", "…keep a screenshot of a sweet message for years", "me", "me"),
                trait("m2", "…adopt a third plant “by accident”", "partner", "me"),
                trait("m3", "…laugh at their own joke before finishing it", "me", "partner"),
                trait("m4", "…start a dance party in the kitchen", "both", "both"),
                trait("m5", "…get us lost while insisting it's a shortcut", "partner", "partner"),
            ),
            GameSummary(4, 5, bothMe = 1, differ = 1),
        )

    private fun talk(
        id: String,
        depth: Int,
        area: String,
        question: String,
        mine: String,
        theirs: String,
    ) = prompt(
        id,
        PromptBody(self = question, hint = "Next time you're on a call, ask about one small step toward it."),
        mapOf("self" to GameAnswer(GameValue(text = mine))),
        mapOf("self" to GameAnswer(GameValue(text = theirs))),
        "text",
        area,
        depth,
    )

    val deepTalk =
        complete(
            round("r3", "deep_talk", "warm-up-to-real", "Warm-up to Real", 3),
            listOf(
                talk(
                    "d1",
                    1,
                    "love_map",
                    "Which smell takes you straight back to childhood?",
                    "Sea salt and sunscreen. Summers at my aunt's place, falling asleep in the car on the way back.",
                    "Fresh simit from the bakery on the corner.",
                ),
                talk(
                    "d2",
                    2,
                    "fondness",
                    "What's something you've changed your mind about since we met?",
                    "That I'm bad at long phone calls.",
                    "That distance means drifting apart. Instead I notice you more.",
                ),
                talk(
                    "d3",
                    3,
                    "shared_dreams",
                    "What's a dream you've stopped talking about? Would you like me to ask about it more?",
                    "Building something of my own that people really use. Yes, ask me.",
                    "Writing a children's book. Maybe not every day.",
                ),
            ),
            GameSummary(3, 3),
        )

    /** The same round while it is played: the partner's side is sealed, and I have answered [mine] cards. */
    fun inPlay(
        round: GameRound,
        mine: Int,
        partnerDone: Int = round.prompts.size,
    ): GameRound {
        val prompts =
            round.prompts.mapIndexed { i, p ->
                p.copy(
                    open = false,
                    theirs = emptyMap(),
                    partnerDone = i < partnerDone,
                    mine =
                        if (i <
                            mine
                        ) {
                            p.mine
                        } else {
                            emptyMap()
                        },
                    myReaction = null,
                    partnerReaction = null,
                    messages = 0,
                )
            }
        val finished = round.card.partnerFinishedAt.takeIf { partnerDone == round.prompts.size }
        return round.copy(
            card =
                round.card.copy(
                    status = "active",
                    summary = null,
                    completedAt = null,
                    myFinishedAt = null,
                    partnerFinishedAt = finished,
                    myDone = mine,
                    partnerDone = partnerDone,
                    canNudge = true,
                ),
            body = round.body.copy(prompts = prompts),
        )
    }
}
