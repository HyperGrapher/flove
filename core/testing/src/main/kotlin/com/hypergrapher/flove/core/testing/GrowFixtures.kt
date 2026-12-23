package com.hypergrapher.flove.core.testing

import com.hypergrapher.flove.core.model.games.AreaKnown
import com.hypergrapher.flove.core.model.games.Experiment
import com.hypergrapher.flove.core.model.games.ExperimentWish
import com.hypergrapher.flove.core.model.games.GameAnswer
import com.hypergrapher.flove.core.model.games.GameRound
import com.hypergrapher.flove.core.model.games.GameStory
import com.hypergrapher.flove.core.model.games.GameSummary
import com.hypergrapher.flove.core.model.games.GameTimeline
import com.hypergrapher.flove.core.model.games.GameValue
import com.hypergrapher.flove.core.model.games.Growth
import com.hypergrapher.flove.core.model.games.GrowthWish
import com.hypergrapher.flove.core.model.games.LearnedSummary
import com.hypergrapher.flove.core.model.games.LearnedThing
import com.hypergrapher.flove.core.model.games.PromptBody
import com.hypergrapher.flove.core.model.games.ResultItem
import com.hypergrapher.flove.core.model.games.RoundPrompt
import com.hypergrapher.flove.core.model.games.SharedWishItem
import com.hypergrapher.flove.core.model.games.Strength
import java.time.LocalDate

/** Rounds of Same Page, Wish List and Grow Together, and What we've learned, as the server returns them. */
@Suppress("TooManyFunctions")
object GrowFixtures {
    private val nextMonth: LocalDate = LocalDate.parse("2027-01-01")

    private fun self(value: GameValue) = mapOf("self" to GameAnswer(value))

    private fun line(
        id: String,
        area: String,
        body: PromptBody,
        mine: Int,
        theirs: Int,
    ) = GameFixtures.prompt(id, body, self(GameValue(n = mine)), self(GameValue(n = theirs)), "scale", area, 2)

    private val adventure =
        PromptBody(
            self = "Our next adventure should be…",
            hint = "Pick a month for the one you both chose.",
            options =
                listOf(
                    GameFixtures.option("city", "A city we don't know", "building-2"),
                    GameFixtures.option("signal", "Nature with no signal", "trees"),
                    GameFixtures.option("festival", "A festival", "ticket"),
                    GameFixtures.option("skill", "A skill we learn together", "graduation-cap"),
                    GameFixtures.option("roots", "Where one of us grew up", "house"),
                ),
        )

    val samePage =
        GameFixtures.complete(
            GameFixtures.round("s1", "same_page", "map-future", "Map of Our Future", 4),
            listOf(
                line(
                    "s1",
                    "everyday_life",
                    PromptBody(
                        self = "Money for good times: spend it on memories now, or save it for later?",
                        low = "Memories now",
                        high = "Save for later",
                        hint = "What's one memory you'd happily pay for again?",
                    ),
                    2,
                    1,
                ),
                GameFixtures.prompt(
                    "s2",
                    adventure,
                    self(GameValue(top = listOf("signal", "city", "roots"))),
                    self(GameValue(top = listOf("signal", "skill", "city"))),
                    "rank",
                    "novelty",
                    2,
                ),
                line(
                    "s3",
                    "distance",
                    PromptBody(
                        self = "While we live apart, how often should we see each other?",
                        low = "When it fits",
                        high = "As often as we can",
                        hint = "What would make one more visit possible: time off, money or energy?",
                    ),
                    5,
                    2,
                ).copy(messages = 2, partnerReaction = "love"),
                line(
                    "s4",
                    "shared_dreams",
                    PromptBody(self = "Where we live someday:", low = "City buzz", high = "Quiet nature"),
                    3,
                    3,
                ),
            ),
            GameSummary(
                3,
                4,
                gap = "s3",
                items =
                    listOf("s1" to "aligned", "s2" to "aligned", "s3" to "chat", "s4" to "aligned")
                        .map { (id, verdict) -> ResultItem(id, verdict) },
            ),
        )

    private fun wish(
        id: String,
        text: String,
        icon: String,
        area: String,
        mine: String,
        shared: Boolean = false,
    ) = GameFixtures.prompt(
        id,
        PromptBody(self = text, icon = icon),
        self(GameValue(consent = mine)),
        if (shared) self(GameValue(consent = "yes")) else emptyMap(),
        "consent",
        area,
    )

    val wishList =
        GameFixtures.complete(
            GameFixtures.round("w1", "wish_list", "closer-with-care", "Closer, With Care", 6),
            listOf(
                wish("w1", "A phones-down hour together every week", "smartphone", "affection", "yes", true),
                wish("w2", "Learning ten words of each other's language", "languages", "novelty", "yes", true),
                wish("w3", "Slow dancing in the kitchen, or on a video call", "music", "affection", "maybe"),
                wish("w4", "Watching the same sunset from where we each are", "sunset", "distance", "yes", true),
                wish("w5", "A handwritten letter each month", "pen-line", "fondness", "no"),
                wish("w6", "Falling asleep on a call together", "moon-star", "affection", "yes"),
            ),
            GameSummary(3, 6, items = listOf("w1", "w2", "w4").map { ResultItem(it, "both") }),
        )

    /** Nothing in common: the pages must say so without a hint of who said what. */
    val noWishes = wishList.copy(card = wishList.card.copy(summary = GameSummary(0, 6)))

    private fun area(
        id: String,
        text: String,
        icon: String,
        area: String,
        rating: Int,
    ) = GameFixtures
        .prompt(
            id,
            PromptBody(self = text, icon = icon),
            self(GameValue(n = rating)),
            emptyMap(),
            "area_rating",
            area,
            2,
        ).copy(key = id)

    private val growth =
        Growth(
            GrowthWish("time", "had one evening a week with no plans except each other"),
            GrowthWish("time", "ate dinner without our phones, even on a call"),
        )

    val experiment =
        Experiment(
            id = "e1",
            roundId = "g1",
            title = "had one evening a week with no plans except each other",
            areaTitle = "Time just for us",
            icon = "hourglass",
            from = "me",
            startsOn = LocalDate.of(2026, 12, 18),
            endsOn = LocalDate.of(2026, 12, 24),
            today = LocalDate.of(2026, 12, 20),
            wishes =
                listOf(
                    ExperimentWish("me", "time", growth.mine!!.wish, "Time just for us", "hourglass"),
                    ExperimentWish("partner", "time", growth.theirs!!.wish, "Time just for us", "hourglass"),
                ),
        )

    val checkUp: GameRound =
        GameFixtures
            .complete(
                GameFixtures
                    .round("g1", "grow_together", "how-are-we-doing", "How Are We Doing", 8)
                    .copy(flow = "checkup"),
                listOf(
                    area("laughing", "Laughing together", "laugh", "fun_play", 1),
                    area("heard", "Feeling heard", "ear", "communication", 2),
                    area("appreciated", "Feeling appreciated", "sparkles", "fondness", 1),
                    area("affection", "Affection", "heart", "affection", 3),
                    area("time", "Time just for us", "hourglass", "everyday_life", 4),
                    area("disagreements", "Handling disagreements", "handshake", "conflict_repair", 3),
                    area("goals", "Supporting each other's goals", "mountain", "support", 2),
                    area("distance", "Feeling close across the distance", "plane", "distance", 2),
                ),
                GameSummary(
                    4,
                    8,
                    match = true,
                    items = listOf("laughing", "heard", "appreciated", "goals").map { ResultItem(it, "strength") },
                ),
            ).let {
                val next = it.body.deckInfo?.copy(freeFrom = nextMonth)
                it.copy(body = it.body.copy(growth = growth, deckInfo = next))
            }

    val withExperiment = checkUp.copy(body = checkUp.body.copy(experiment = experiment))

    /** Most of it felt hard for both of us. */
    val gentle =
        checkUp.copy(
            card = checkUp.card.copy(summary = GameSummary(0, 8, match = true, gentle = true)),
        )

    /** The talk deck of Grow Together with the word that stops an argument. */
    val repairKit =
        GameFixtures.complete(
            GameFixtures.round("r1", "grow_together", "repair-kit", "Repair Kit", 2),
            listOf(
                GameFixtures.prompt(
                    "r1",
                    PromptBody(
                        self = "After an argument, what helps you first?",
                        hint = "Tell each other how long “a while” is.",
                        options =
                            listOf(
                                GameFixtures.option("quiet", "Some quiet time", "moon"),
                                GameFixtures.option("hug", "A hug, or a soft voice", "heart"),
                            ),
                    ),
                    self(GameValue(option = "hug")),
                    self(GameValue(option = "hug")),
                    "choice",
                    "conflict_repair",
                    2,
                ),
                GameFixtures
                    .prompt(
                        "r2",
                        PromptBody(self = "A silly word that means “let's pause for ten minutes”:"),
                        self(GameValue(text = "Pineapple")),
                        self(GameValue(text = "Toaster")),
                        "text",
                        "conflict_repair",
                        2,
                    ).copy(special = RoundPrompt.SPECIAL_PAUSE_WORD),
            ),
            GameSummary(
                1,
                1,
                items = listOf(ResultItem("r1", "aligned"), ResultItem("r2", "both")),
            ),
        )

    val learned =
        LearnedSummary(
            premium = true,
            story =
                GameStory(
                    rounds = 12,
                    learned = 18,
                    reactions = 96,
                    wishes = 3,
                ),
            areas =
                mapOf(
                    "love_map" to AreaKnown(5, 5, 8),
                    "fondness" to AreaKnown(3, 1, 2),
                    "support" to AreaKnown(6, 7, 8),
                    "communication" to AreaKnown(2, 1, 2),
                    "conflict_repair" to AreaKnown(1),
                    "fun_play" to AreaKnown(8, 9, 10),
                    "novelty" to AreaKnown(4, 2, 4),
                    "affection" to AreaKnown(3),
                    "shared_dreams" to AreaKnown(5, 2, 4),
                    "everyday_life" to AreaKnown(4, 3, 6),
                    "distance" to AreaKnown(2),
                ),
            learned =
                GameFixtures.knowMe.prompts.flatMap { p ->
                    listOfNotNull(
                        p.theirs["self"]?.value?.let {
                            LearnedThing(p.id + "p", "r1", "partner", it, p.kind, p.area, p.body, GameFixtures.now)
                        },
                        p.mine["self"]?.value?.let {
                            LearnedThing(p.id + "m", "r1", "me", it, p.kind, p.area, p.body, GameFixtures.now)
                        },
                    )
                },
            strengths =
                listOf(
                    Strength("Laughing together", "laugh", "fun_play"),
                    Strength("Feeling heard", "ear", "communication"),
                    Strength("Feeling appreciated", "sparkles", "fondness"),
                    Strength("Supporting each other's goals", "mountain", "support"),
                ),
            strengthCount = 4,
            wishes =
                wishList.prompts.filter { it.theirs.isNotEmpty() }.map {
                    SharedWishItem(it.id, "w1", it.body.self, it.body.icon, it.area, GameFixtures.now, it.id)
                },
            experiment = experiment,
        )

    /** What a free couple gets: the map, the counts and the experiment. */
    val learnedFree = learned.copy(premium = false, learned = null, strengths = null, wishes = null)

    /** Seven weeks of rounds for the charts of Our games. */
    val timeline =
        GameTimeline(
            byType =
                mapOf(
                    "know_me" to 6,
                    "this_or_that" to 2,
                    "most_likely" to 1,
                    "deep_talk" to 1,
                    "same_page" to 1,
                    "grow_together" to 1,
                ),
            knowMe = GameFixtures.story.trend,
        )

    /** A free couple that has done this month's check-up, below the level the talk decks open at. */
    val limited =
        GameFixtures.playing.copy(
            decks =
                GameFixtures.playing.decks.map {
                    when (it.key) {
                        "how-are-we-doing" -> {
                            it.copy(
                                freeFrom = nextMonth,
                                lastPlayedAt = GameFixtures.now,
                            )
                        }

                        "map-future" -> {
                            it.copy(eligible = 0, fresh = 0, opensAt = 2)
                        }

                        else -> {
                            it
                        }
                    }
                },
        )
}
