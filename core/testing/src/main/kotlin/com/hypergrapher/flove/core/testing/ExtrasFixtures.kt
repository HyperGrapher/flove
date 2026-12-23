package com.hypergrapher.flove.core.testing

import com.hypergrapher.flove.core.model.games.BucketItem
import com.hypergrapher.flove.core.model.games.CheckIn
import com.hypergrapher.flove.core.model.games.CheckInCard
import com.hypergrapher.flove.core.model.games.CheckInExperiment
import com.hypergrapher.flove.core.model.games.CheckInQuestion
import com.hypergrapher.flove.core.model.games.CheckInValue
import com.hypergrapher.flove.core.model.games.CupResult
import com.hypergrapher.flove.core.model.games.CupState
import com.hypergrapher.flove.core.model.games.CupWay
import com.hypergrapher.flove.core.model.games.DateIdea
import com.hypergrapher.flove.core.model.games.Experiment
import com.hypergrapher.flove.core.model.games.ExtrasState
import com.hypergrapher.flove.core.model.games.RepairStep
import java.time.Instant
import java.time.LocalDate

/** Explore's extras (M16) for tests and screenshots, with the texts of `content/`. */
@Suppress("MagicNumber") // the numbers are the data
object ExtrasFixtures {
    private val now: Instant = GameFixtures.now
    private val monday: LocalDate = LocalDate.of(2026, 12, 14)

    private fun question(
        key: String,
        self: String,
        reveal: String,
        area: String,
        low: String? = null,
        high: String? = null,
        hint: String? = null,
    ) = CheckInQuestion(
        key,
        if (low == null) CheckInQuestion.TEXT else CheckInQuestion.HEARTS,
        area,
        self,
        reveal,
        low,
        high,
        hint,
    )

    private val questions =
        listOf(
            question(
                "connected",
                self = "How connected did you feel this week?",
                reveal = "How connected you felt",
                area = "affection",
                low = "A bit far",
                high = "Very close",
            ),
            question(
                "moment",
                self = "A moment with {partner} you'd like to keep",
                reveal = "A moment you'd like to keep",
                area = "fondness",
                hint = "A sentence is enough",
            ),
            question(
                "heard",
                self = "How well did you feel listened to?",
                reveal = "How well you felt listened to",
                area = "communication",
                low = "Not so much",
                high = "Fully",
            ),
            question(
                "hard",
                self = "Something that was hard this week",
                reveal = "Something that was hard",
                area = "support",
                hint = "About life, not about blame",
            ),
            question(
                "fun",
                self = "How much did we laugh together?",
                reveal = "How much you laughed together",
                area = "fun_play",
                low = "Hardly",
                high = "A lot",
            ),
            question(
                "next_week",
                self = "One small thing that would make next week good",
                reveal = "What would make next week good",
                area = "everyday_life",
                hint = "Something {partner} could join in",
            ),
        )

    private val experimentQuestion =
        CheckInQuestion("experiment", CheckInQuestion.EXPERIMENT, "", "Did we try it this week?", "Your experiment")

    val experiment =
        CheckInExperiment(
            "e1",
            "we had one evening a week without our phones",
            "me",
            endsOn = LocalDate.of(2026, 12, 20),
        )

    /** Fresh, with the experiment's question. */
    val fresh =
        CheckIn(
            "c1",
            "2026-W51",
            monday,
            cards = (questions + experimentQuestion).mapIndexed { i, q -> CheckInCard("k${i + 1}", q) },
            experiment = experiment,
        )

    /** The same week without an experiment. */
    val plain = fresh.copy(cards = fresh.cards.dropLast(1), experiment = null)

    private val mine =
        listOf(
            CheckInValue(n = 5),
            CheckInValue(text = "When you called from the tram just to say hi."),
            CheckInValue(n = 4),
            CheckInValue(text = "The deadline at work. I was short with you on Tuesday."),
            CheckInValue(n = 3),
            null,
            CheckInValue(tried = CheckInValue.YES),
        )
    private val theirs =
        listOf(
            CheckInValue(n = 4),
            CheckInValue(text = "Our film on Sunday, even with the bad connection."),
            CheckInValue(n = 5),
            null,
            CheckInValue(n = 5),
            CheckInValue(text = "A long breakfast call on Saturday."),
            CheckInValue(tried = CheckInValue.YES),
        )

    val answers: Map<String, CheckInValue> =
        fresh.cards
            .zip(mine)
            .mapNotNull { (card, value) -> value?.let { card.question.key to it } }
            .toMap()

    val waiting = fresh.copy(mineDoneAt = now, cards = fresh.cards.zip(mine) { card, m -> card.copy(mine = m) })

    /** A Wednesday. */
    val lateUntil: Instant = Instant.parse("2026-12-23T12:00:00Z")

    /** Both done: everything side by side. */
    val open =
        waiting.copy(
            open = true,
            partnerDoneAt = now,
            cards =
                waiting.cards.zip(theirs).mapIndexed { i, (card, t) ->
                    card.copy(
                        theirs = t,
                        myReaction = "love".takeIf { i == 1 },
                        partnerReaction = "proud".takeIf { i == 3 },
                        messages = if (i == 1) 2 else 0,
                    )
                },
            experiment = experiment.copy(status = Experiment.STATUS_TRIED),
        )

    val ways =
        listOf(
            CupWay(
                "time_together",
                "clock",
                "Time together",
                "Undivided attention, near or far",
                "From a distance, an evening call with no plans counts.",
                listOf("Keep one evening free for {partner}, without a plan"),
            ),
            CupWay(
                "kind_words",
                "message-circle-heart",
                "Kind words",
                "Being told, out loud or written",
                "Words travel well: a voice note reaches as far as you need.",
                listOf("Tell {partner} one thing you admired this week"),
            ),
            CupWay(
                "touch_or_voice",
                "hand-heart",
                "Touch, or a voice close by",
                "Hugs, or a voice on the line",
                "When you can't hug, a voice close by helps more than you think.",
                listOf("Record a goodnight voice note for {partner}"),
            ),
            CupWay(
                "little_surprises",
                "gift",
                "Little surprises",
                "Small things that say “I thought of you”",
                "A photo from your walk is a surprise too.",
                listOf("Send {partner} a song that made you think of them"),
            ),
            CupWay(
                "help_with_things",
                "hand-helping",
                "Help with things",
                "Taking something off my plate",
                "You can take over a booking or a search from anywhere.",
                listOf("Ask {partner}: “What can I take off your plate?”"),
            ),
            CupWay(
                "support_for_goals",
                "target",
                "Support for my goals",
                "Cheering on what I'm building",
                "A message right before the big moment works from any country.",
                listOf("Ask {partner} how the thing they're building is going"),
            ),
            CupWay(
                "play_and_laughter",
                "laugh",
                "Play and laughter",
                "Being silly together",
                "Play a quick round in Flove, or send the worst joke you know.",
                listOf("Send {partner} the clip that made you laugh"),
            ),
        )

    val cup =
        CupState(
            mine =
                CupResult(
                    ways.map { it.key }.zip(listOf(5, 4, 5, 2, 1, 3, 2)).toMap(),
                    listOf("time_together", "touch_or_voice", "kind_words"),
                    now,
                ),
            partner =
                CupResult(
                    ways.map { it.key }.zip(listOf(4, 5, 2, 3, 5, 1, 3)).toMap(),
                    listOf("kind_words", "help_with_things", "time_together"),
                    now,
                ),
            partnerDone = true,
            earlier = listOf(CupResult(top3 = listOf("little_surprises"), at = Instant.parse("2026-11-08T18:00:00Z"))),
        )

    val ideas =
        listOf(
            DateIdea(
                "i1",
                "movie_in_sync",
                "Movie night in sync",
                "Press play at the same second and keep the call open.",
                "popcorn",
                "2 h",
                listOf("apart", "at_home", "free"),
                sort = 1,
            ),
            DateIdea(
                "i2",
                "same_recipe",
                "Cook the same recipe on a call",
                "Same dish, two kitchens. Eat together at the end.",
                "chef-hat",
                "1 h",
                listOf("apart", "at_home"),
                sort = 2,
            ),
            DateIdea(
                "i3",
                "museum_tour",
                "A museum tour online",
                "Pick a museum with an online tour and choose one piece each to take home.",
                "landmark",
                "1 h",
                listOf("apart", "at_home", "free"),
                sort = 3,
            ),
            DateIdea(
                "i4",
                "colour_hunt",
                "A colour hunt",
                "Pick a colour in the morning and send each other everything you find.",
                "palette",
                "1 day",
                listOf("apart", "outside", "free"),
                sort = 4,
            ),
            DateIdea(
                "i5",
                "picnic_park",
                "A picnic with whatever is at home",
                "A blanket, two forks, and an hour without phones.",
                "sandwich",
                "2 h",
                listOf("together", "outside", "free"),
                sort = 5,
            ),
        )

    val bucket =
        listOf(
            BucketItem("b1", "Learn ten words of each other's language", BucketItem.WISH_LIST, "wl:words", "me", now),
            BucketItem(
                "b2",
                "See the northern lights",
                createdBy = "partner",
                createdAt = now.minusSeconds(86_400 * 40),
            ),
            BucketItem("b3", "An evening each week that is only ours", BucketItem.SAME_PAGE, "sp:1", "partner", now),
            BucketItem("b4", "Take a pottery class", createdBy = "me", createdAt = now.minusSeconds(86_400 * 9)),
            BucketItem(
                "b5",
                "Watch the same sunset from where we each are",
                BucketItem.DATE_IDEA,
                "sunset",
                "me",
                now.minusSeconds(86_400 * 20),
                now.minusSeconds(86_400 * 5),
                "partner",
            ),
            BucketItem(
                "b6",
                "Cook a full Turkish breakfast",
                createdBy = "partner",
                createdAt = now.minusSeconds(86_400 * 30),
                doneAt = now.minusSeconds(86_400 * 24),
                doneBy = "me",
            ),
        )

    val steps =
        listOf(
            RepairStep(
                "pause",
                "hourglass",
                "Pause",
                "Take 20 minutes apart",
                "A racing heart makes it hard to hear each other. Step away kindly, and say when you'll be back.",
                "“I want to get this right. Can we pause and talk in twenty minutes?”",
            ),
            RepairStep(
                "calm",
                "wind",
                "Calm",
                "Do something soothing",
                "A walk, a shower, music. Try not to replay the argument in your head.",
                "“I'm not leaving this. I'm just getting calm.”",
            ),
            RepairStep(
                "listen",
                "ear",
                "Listen",
                "Start with what they felt",
                "Before your side, say back what you heard. You don't have to agree yet.",
                "“It sounds like you felt left out when I didn't call.”",
            ),
            RepairStep(
                "own",
                "hand-heart",
                "Own",
                "Take your part",
                "Name one thing you'd do differently. Keep it short and specific.",
                "“I got defensive, and I'm sorry. Next time I'll tell you when I'm stressed.”",
            ),
            RepairStep(
                "reconnect",
                "heart-handshake",
                "Reconnect",
                "Close the loop",
                "End with something warm: a hug, a call, a plan for tomorrow.",
                "“Thank you for talking it through. A film on Friday?”",
            ),
        )

    /** Nothing done yet: the content only. */
    val empty = ExtrasState("2026-W51", monday, LocalDate.of(2026, 12, 18), ways = ways, steps = steps, ideasLeft = 80)

    val full =
        empty.copy(
            checkin = waiting,
            cup = cup,
            matches = ideas.takeLast(3),
            bucket = bucket,
            pauseWord = "pistachio",
        )
}
