package com.hypergrapher.flove.core.model.games

import java.time.Instant

/** The one thing Explore puts on top (docs/design/13-explore-games.md §5.3). */
sealed interface YourMove {
    data class Reveal(
        val round: RoundCard,
    ) : YourMove

    data class Turn(
        val round: RoundCard,
    ) : YourMove

    /** One quick and one deeper deck to choose from; [deep] is null when no deep deck can be played. */
    data class Pick(
        val quick: GameDeck?,
        val deep: GameDeck?,
    ) : YourMove
}

enum class GameMood { Laugh, Learn, Deep, Plan, Closer }

object ExploreRules {
    /** Decks the grid shows at most. */
    const val GRID_SIZE = 6
    private const val QUICK_MINUTES = 5

    fun moods(type: GameType): Set<GameMood> =
        when (type) {
            GameType.KnowMe -> setOf(GameMood.Learn, GameMood.Laugh)
            GameType.ThisOrThat, GameType.MostLikely -> setOf(GameMood.Laugh)
            GameType.DeepTalk -> setOf(GameMood.Deep, GameMood.Learn)
            GameType.SamePage -> setOf(GameMood.Plan)
            GameType.WishList -> setOf(GameMood.Closer, GameMood.Plan)
            GameType.GrowTogether -> setOf(GameMood.Closer, GameMood.Deep)
        }

    /** About how long a round takes, in minutes. */
    @Suppress("MagicNumber") // this is the table
    fun minutes(type: GameType): Int =
        when (type) {
            GameType.KnowMe -> 5
            GameType.ThisOrThat -> 3
            GameType.MostLikely -> 4
            GameType.DeepTalk -> 10
            GameType.SamePage -> 6
            GameType.WishList -> 4
            GameType.GrowTogether -> 8
        }

    /** The moods worth a chip: those at least one of the live types has. */
    fun moodChips(types: List<GameType>): List<GameMood> = GameMood.entries.filter { m -> types.any { m in moods(it) } }

    /** A round to reveal always wins, then my turn (the partner's finished ones first), then something new. */
    fun yourMove(state: ExploreState): YourMove {
        state.reveal.firstOrNull()?.let { return YourMove.Reveal(it) }
        state.open
            .filter { it.myTurn }
            .maxWithOrNull(compareBy<RoundCard> { it.partnerFinishedAt != null }.thenBy { it.createdAt })
            ?.let { return YourMove.Turn(it) }
        return YourMove.Pick(
            quick = pick(state) { minutes(it) <= QUICK_MINUTES },
            deep = pick(state) { minutes(it) > QUICK_MINUTES },
        )
    }

    /** The deck of these types we played longest ago (never played first), in the order of the types. */
    private fun pick(
        state: ExploreState,
        fits: (GameType) -> Boolean,
    ): GameDeck? =
        state.decks
            .filter { deck -> deck.type?.let(fits) == true && deck.playable && canStart(deck, state.premium) }
            .filter { it.openRound == null }
            .minByOrNull { it.lastPlayedAt ?: Instant.MIN }

    fun canStart(
        deck: GameDeck,
        premium: Boolean,
    ): Boolean = deck.openRound != null || (deck.freeFrom == null && (premium || !deck.premium))

    /** Decks with an open round first, then the most fresh prompts within our level; premium decks are in it too. */
    fun gridDecks(state: ExploreState): List<GameDeck> =
        state.decks
            .filter { it.type != null }
            .sortedWith(
                compareByDescending<GameDeck> { it.openRound != null }
                    .thenByDescending { it.playable && it.freeFrom == null }
                    .thenByDescending { it.fresh }
                    .thenBy { it.premium },
            ).take(GRID_SIZE)

    /** The deck "Play live" starts: the live-capable type we played last, else the first one. */
    fun liveDeck(state: ExploreState): GameDeck? {
        val liveTypes =
            state.types
                .filter { it.liveOk }
                .map { it.key }
                .toSet()
        val candidates = state.decks.filter { it.typeKey in liveTypes && it.playable && canStart(it, state.premium) }
        return candidates.filter { it.lastPlayedAt != null }.maxByOrNull { checkNotNull(it.lastPlayedAt) }
            ?: candidates.firstOrNull()
    }
}
