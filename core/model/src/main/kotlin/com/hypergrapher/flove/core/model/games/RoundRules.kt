package com.hypergrapher.flove.core.model.games

import kotlin.math.abs

/** What an open card says. A mismatch is a discovery, never a mistake (docs/design/13-explore-games.md §14). */
enum class CardVerdict {
    /** Know Me: both guesses landed. */
    SyncBoth,
    Sync,
    Close,
    NowYouKnow,
    SamePick,
    TinyDebate,
    AgreeOne,
    AgreeBoth,
    BothSaidMe,
    Differ,
    Shared,

    /** Same Page and talk decks: close to each other, or far enough apart to talk about. */
    Aligned,
    WorthAChat,
    Passed,
    ;

    /** Counts as a match in strips and rings. */
    val match: Boolean get() =
        this in setOf(SyncBoth, Sync, Close, SamePick, AgreeOne, AgreeBoth, BothSaidMe, Shared, Aligned)
}

enum class GuessResult { Same, Close, New }

/** One rung of Deep Talk: which cards are on it, and how far each of us is. */
data class Rung(
    val depth: Int,
    val prompts: List<RoundPrompt>,
    val mineDone: Int,
    val partnerDone: Int,
) {
    val open: Boolean get() = prompts.all { it.open }
}

/** Where I am in a round. */
sealed interface RoundStep {
    /** The next thing to answer: card [index] in [role]. */
    data class Answer(
        val index: Int,
        val role: String,
    ) : RoundStep

    /** Every card has my answer and the turn is not finished yet. */
    data object ReadyToFinish : RoundStep

    data object Waiting : RoundStep

    data object Reveal : RoundStep

    data object Ended : RoundStep
}

@Suppress("TooManyFunctions") // the rules of a round in one place, without state
object RoundRules {
    private const val SELF = RoundPrompt.ROLE_SELF
    private const val GUESS = RoundPrompt.ROLE_GUESS

    fun step(round: GameRound): RoundStep =
        when {
            round.card.complete -> RoundStep.Reveal
            !round.card.active -> RoundStep.Ended
            round.card.myFinishedAt != null -> RoundStep.Waiting
            else -> nextAnswer(round) ?: RoundStep.ReadyToFinish
        }

    /** The first card I have not answered in every role. Know Me asks about me before it asks for my guess. */
    fun nextAnswer(
        round: GameRound,
        from: Int = 0,
    ): RoundStep.Answer? {
        val order = round.prompts.indices.drop(from) + round.prompts.indices.take(from)
        for (index in order) {
            val role = round.roles.firstOrNull { it !in round.prompts[index].mine } ?: continue
            return RoundStep.Answer(index, role)
        }
        return null
    }

    fun doneCount(round: GameRound): Int = round.prompts.count { it.answeredBy(round.roles) }

    /** My answer can still change: my turn is open and the partner has not seen the card. */
    fun editable(
        round: GameRound,
        prompt: RoundPrompt,
    ): Boolean = round.card.active && round.card.myFinishedAt == null && !prompt.open

    fun rungs(round: GameRound): List<Rung> =
        round.prompts.groupBy { it.depth }.toSortedMap().map { (depth, cards) ->
            Rung(depth, cards, cards.count { SELF in it.mine }, cards.count { it.partnerDone })
        }

    /** How a guess landed: the same option, or for hearts one step apart. Null when either side has no answer. */
    fun guess(
        guess: GameAnswer?,
        answer: GameAnswer?,
    ): GuessResult? {
        val g = guess?.value ?: return null
        val a = answer?.value ?: return null
        val gn = g.n
        val an = a.n
        return when {
            gn != null && an != null && abs(gn - an) == 1 -> GuessResult.Close
            g == a -> GuessResult.Same
            else -> GuessResult.New
        }
    }

    /** The same rules as `private.game_results`, for one open card. */
    fun verdict(
        typeKey: String,
        prompt: RoundPrompt,
    ): CardVerdict {
        if (typeKey == GameType.KnowMe.key) return knowMe(prompt)
        val mine = prompt.mine[SELF]?.value
        val theirs = prompt.theirs[SELF]?.value
        if (mine == null || theirs == null) return CardVerdict.Passed
        return when (typeKey) {
            GameType.ThisOrThat.key -> if (mine == theirs) CardVerdict.SamePick else CardVerdict.TinyDebate
            GameType.MostLikely.key -> mostLikely(mine.who, theirs.who)
            GameType.SamePage.key, GameType.GrowTogether.key -> samePage(prompt.kind, mine, theirs)
            else -> CardVerdict.Shared
        }
    }

    private fun samePage(
        kind: String,
        mine: GameValue,
        theirs: GameValue,
    ): CardVerdict {
        val aligned =
            when (kind) {
                KIND_SCALE -> abs((mine.n ?: 0) - (theirs.n ?: 0)) <= 1
                KIND_RANK -> sharedPicks(mine, theirs).size >= 2
                KIND_CHOICE -> mine.option == theirs.option
                else -> return CardVerdict.Shared
            }
        return if (aligned) CardVerdict.Aligned else CardVerdict.WorthAChat
    }

    fun sharedPicks(
        mine: GameValue?,
        theirs: GameValue?,
    ): Set<String> = mine?.top.orEmpty().intersect(theirs?.top.orEmpty().toSet())

    /** The cards a result names: shared wishes, or the areas we both find strong. The answers themselves stay private. */
    fun named(round: GameRound): List<RoundPrompt> {
        val ids =
            round.card.summary
                ?.items
                .orEmpty()
                .map { it.id }
        return round.prompts.filter { it.id in ids }
    }

    /** The one card worth a chat (Same Page and talk decks). */
    fun gap(round: GameRound): RoundPrompt? =
        round.card.summary
            ?.gap
            ?.let(round::prompt)

    private fun knowMe(prompt: RoundPrompt): CardVerdict {
        val results =
            listOfNotNull(
                guess(prompt.mine[GUESS], prompt.theirs[SELF]),
                guess(prompt.theirs[GUESS], prompt.mine[SELF]),
            )
        val landed = results.filter { it != GuessResult.New }
        return when {
            results.isEmpty() -> CardVerdict.Passed
            landed.size == 2 -> CardVerdict.SyncBoth
            GuessResult.Same in landed -> CardVerdict.Sync
            landed.isNotEmpty() -> CardVerdict.Close
            else -> CardVerdict.NowYouKnow
        }
    }

    private fun mostLikely(
        mine: String?,
        theirs: String?,
    ): CardVerdict =
        when {
            mine == WHO_ME && theirs == WHO_ME -> CardVerdict.BothSaidMe
            mine == WHO_BOTH && theirs == WHO_BOTH -> CardVerdict.AgreeBoth
            setOf(mine, theirs) == setOf(WHO_ME, WHO_PARTNER) -> CardVerdict.AgreeOne
            else -> CardVerdict.Differ
        }

    /** The matches of a finished round in card order, for the little strips (null: passed). */
    fun strip(summary: GameSummary): List<Boolean?> =
        summary.items.map { item ->
            if (item.guesses.isNotEmpty()) {
                val verdicts = item.guesses.values.filterNotNull()
                if (verdicts.isEmpty()) null else verdicts.any { it != "new" }
            } else {
                item.verdict?.let { it !in MISSES }
            }
        }

    /** One prompt for the next call: what is worth a chat, the exchange we liked most, else the deepest one. */
    fun callPrompt(round: GameRound): RoundPrompt? =
        gap(round) ?: round.prompts
            .filter { verdict(round.card.typeKey, it) == CardVerdict.Shared }
            .maxWithOrNull(
                compareBy<RoundPrompt> { listOfNotNull(it.myReaction, it.partnerReaction).size }.thenBy { it.depth },
            ) ?: round.prompts.lastOrNull()

    private val MISSES = setOf("debate", "differ", "chat")
    const val KIND_CHOICE = "choice"
    const val KIND_SCALE = "scale"
    const val KIND_WHO = "who"
    const val KIND_TEXT = "text"
    const val KIND_RANK = "rank"
    const val KIND_CONSENT = "consent"
    const val KIND_AREA = "area_rating"
    private const val WHO_ME = "me"
    private const val WHO_PARTNER = "partner"
    private const val WHO_BOTH = "both"
}
