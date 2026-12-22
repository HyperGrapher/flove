package com.hypergrapher.flove.feature.games

import com.hypergrapher.flove.core.model.games.GameRound
import com.hypergrapher.flove.core.model.games.GameType
import com.hypergrapher.flove.core.model.games.RoundPrompt
import com.hypergrapher.flove.core.model.games.RoundRules

/** What the round screen shows. */
sealed interface RoundPage {
    data object Loading : RoundPage

    data object Failed : RoundPage

    /** The round is not ours or does not exist any more. */
    data object Gone : RoundPage

    data object Ended : RoundPage

    /** An older finished round that only Premium keeps open. */
    data object Locked : RoundPage

    /** Answering card [index] as [role]. */
    data class Play(
        val index: Int,
        val role: String,
    ) : RoundPage

    /** A check-up: all areas at once, then one to grow, then the wish for it. */
    data class CheckUp(
        val stage: CheckUpStage,
    ) : RoundPage

    /** Every card has my answer; one tap hands my turn over. */
    data object Ready : RoundPage

    /** A card that opens on its own (live, Deep Talk), right after I answered it. */
    data class Card(
        val index: Int,
        val flipped: Boolean,
    ) : RoundPage

    data object Waiting : RoundPage

    /** The finished round, card by card. */
    data class Reveal(
        val index: Int,
        val flipped: Boolean,
    ) : RoundPage

    /** What we share, all at once: the shared wishes, or our strengths and both wishes of a check-up. */
    data object Together : RoundPage

    /** [fresh] right after the reveal; otherwise it is a past round opened again. */
    data class Results(
        val fresh: Boolean,
    ) : RoundPage
}

enum class CheckUpStage { Rate, Pick, Wish }

/** Where I am on this phone; the server only knows the answers. */
data class RoundPlace(
    val index: Int? = null,
    val role: String = RoundPrompt.ROLE_SELF,
    /** The card I am looking at after answering it, in rounds that open card by card. */
    val card: Int? = null,
    /** Cards that turned over in front of me. */
    val seen: Set<String> = emptySet(),
    val revealAt: Int = 0,
    /** The reveal has begun; before that it starts at the first card that did not turn over live. */
    val revealing: Boolean = false,
    val results: Boolean = false,
    val stage: CheckUpStage = CheckUpStage.Rate,
    /** It was already revealed when I opened it. */
    val past: Boolean = false,
) : java.io.Serializable

/** The one rule for which page a round shows, without any state of its own. */
object RoundPages {
    fun page(
        round: GameRound,
        place: RoundPlace,
    ): RoundPage {
        val card = place.card?.let { index -> round.prompts.getOrNull(index)?.let { index to it } }
        return when {
            card != null -> RoundPage.Card(card.first, card.second.open && card.second.id in place.seen)
            round.card.complete -> finished(round, place)
            !round.card.active -> RoundPage.Ended
            round.card.myFinishedAt != null -> RoundPage.Waiting
            round.card.checkUp -> RoundPage.CheckUp(place.stage)
            place.index != null -> RoundPage.Play(place.index, place.role)
            else -> RoundPage.Ready
        }
    }

    private fun finished(
        round: GameRound,
        place: RoundPlace,
    ): RoundPage {
        val at = if (place.past) place else beginReveal(round, place)
        val prompt = round.prompts.getOrNull(at.revealAt)
        return when {
            place.past -> RoundPage.Results(fresh = false)
            at.results -> RoundPage.Results(fresh = true)
            together(round) -> RoundPage.Together
            prompt == null -> RoundPage.Results(fresh = true)
            else -> RoundPage.Reveal(at.revealAt, prompt.id in at.seen)
        }
    }

    /** Wishes and ratings are never shown card by card: that would tell which ones are not shared. */
    fun together(round: GameRound): Boolean = round.card.checkUp || round.card.typeKey == GameType.WishList.key

    /** Where a round opens: past the reveal, at its first card, or at the first card without my answer. */
    fun start(round: GameRound): RoundPlace {
        if (round.card.complete) return RoundPlace(past = round.card.myRevealedAt != null)
        val next = RoundRules.nextAnswer(round)
        if (round.card.checkUp) {
            return RoundPlace(stage = if (next == null) CheckUpStage.Pick else CheckUpStage.Rate)
        }
        return RoundPlace(index = next?.index, role = next?.role ?: RoundPrompt.ROLE_SELF)
    }

    /** After my answer to what I look at: the guess, the card itself when it opens on its own, or the next card. */
    fun afterAnswer(
        round: GameRound,
        place: RoundPlace,
        showCard: Boolean,
    ): RoundPlace {
        val index = place.index ?: return place
        val prompt = round.prompts[index]
        val missing = round.roles.firstOrNull { it !in prompt.mine }
        return when {
            missing != null -> {
                place.copy(role = missing)
            }

            place.role != round.roles.last() && prompt.mine[place.role]?.passed == false -> {
                place.copy(
                    role = round.roles.last(),
                )
            }

            showCard -> {
                place.copy(card = index)
            }

            else -> {
                next(round, place)
            }
        }
    }

    /** The card after this one, back to one I left out, or the end. */
    fun next(
        round: GameRound,
        place: RoundPlace,
    ): RoundPlace {
        val at = place.index ?: return place.copy(card = null)
        val following = round.prompts.getOrNull(at + 1)
        if (following != null && RoundRules.editable(round, following)) {
            val role = round.roles.firstOrNull { it !in following.mine } ?: round.roles.first()
            return place.copy(index = at + 1, role = role, card = null)
        }
        val open = RoundRules.nextAnswer(round, at + 1)
        return place.copy(index = open?.index, role = open?.role ?: RoundPrompt.ROLE_SELF, card = null)
    }

    /** One step back: from the guess to my answer, or to the card before that I may still change. */
    fun previous(
        round: GameRound,
        place: RoundPlace,
    ): RoundPlace? =
        if (round.card.checkUp) {
            CheckUpStage.entries.getOrNull(place.stage.ordinal - 1)?.let { place.copy(stage = it) }
        } else {
            previousCard(round, place)
        }

    private fun previousCard(
        round: GameRound,
        place: RoundPlace,
    ): RoundPlace? {
        val at = place.index ?: round.prompts.size
        if (place.index != null && place.role != round.roles.first()) return place.copy(role = round.roles.first())
        val before = (at - 1 downTo 0).firstOrNull { RoundRules.editable(round, round.prompts[it]) } ?: return null
        return place.copy(index = before, role = round.roles.last())
    }

    fun beginReveal(
        round: GameRound,
        place: RoundPlace,
    ): RoundPlace =
        if (place.revealing || place.results ||
            together(round)
        ) {
            place
        } else {
            nextReveal(round, place, from = 0)
        }

    /** The next card of the reveal I have not turned yet; past the last one come the results. */
    fun nextReveal(
        round: GameRound,
        place: RoundPlace,
        from: Int = place.revealAt + 1,
    ): RoundPlace {
        if (together(round)) return place.copy(results = true)
        val next = (from..round.prompts.lastIndex).firstOrNull { round.prompts[it].id !in place.seen }
        return if (next ==
            null
        ) {
            place.copy(results = true, card = null)
        } else {
            place.copy(revealAt = next, revealing = true, card = null)
        }
    }
}
