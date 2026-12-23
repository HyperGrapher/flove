package com.hypergrapher.flove.core.testing

import com.hypergrapher.flove.core.model.ThreadMessage
import com.hypergrapher.flove.core.model.games.BucketItem
import com.hypergrapher.flove.core.model.games.CheckIn
import com.hypergrapher.flove.core.model.games.CheckInValue
import com.hypergrapher.flove.core.model.games.CupResult
import com.hypergrapher.flove.core.model.games.CupRules
import com.hypergrapher.flove.core.model.games.CupState
import com.hypergrapher.flove.core.model.games.DateIdeas
import com.hypergrapher.flove.core.model.games.ExtrasState
import com.hypergrapher.flove.core.network.ExtrasDataSource
import kotlinx.coroutines.CompletableDeferred
import java.time.Instant
import java.util.concurrent.CopyOnWriteArrayList

/** The functions of Explore's extras on an in-memory [current] state; the rules of the server are only sketched. */
@Suppress("TooManyFunctions") // one per server function
class FakeExtrasDataSource : ExtrasDataSource {
    var current = ExtrasState()
    var checkIn = CheckIn("c1", "2026-W52", java.time.LocalDate.of(2026, 12, 21))
    var ideas = DateIdeas()

    /** Ideas the partner has said yes to. */
    val partnerYes = mutableSetOf<String>()
    val threads = mutableMapOf<String, List<ThreadMessage>>()
    val calls: MutableList<String> = CopyOnWriteArrayList()

    /** Every call fails with this until it is cleared. */
    var error: Throwable? = null

    /** Only Finish fails with this. */
    var finishError: Throwable? = null

    /** While set, a saved cup is stored but its answer doesn't come back until this completes (review M19 L11). */
    var holdCup: CompletableDeferred<Unit>? = null

    private fun record(call: String) {
        error?.let { throw it }
        calls += call
    }

    /** How often the whole state was read. */
    var stateReads = 0

    override suspend fun state(): ExtrasState {
        error?.let { throw it }
        stateReads++
        return current
    }

    override suspend fun startCheckIn(): CheckIn {
        record("start check-in")
        current = current.copy(checkin = checkIn)
        return checkIn
    }

    var checkInReads = 0

    override suspend fun checkIn(id: String): CheckIn {
        error?.let { throw it }
        checkInReads++
        return checkIn
    }

    override suspend fun answerCheckIn(
        id: String,
        answers: Map<String, CheckInValue?>,
        done: Boolean,
    ): CheckIn {
        finishError?.let { throw it }
        record("answer ${answers.keys.sorted().joinToString(",")} $done")
        val both = done && checkIn.partnerDone
        checkIn =
            checkIn.copy(
                mineDoneAt = Instant.EPOCH.takeIf { done },
                open = both,
                cards = checkIn.cards.map { c -> c.copy(mine = answers[c.question.key] ?: c.mine) },
            )
        current = current.copy(checkin = checkIn)
        return checkIn
    }

    override suspend fun markCheckInRevealed(id: String) {
        record("revealed $id")
        checkIn = checkIn.copy(revealed = true)
        current = current.copy(checkin = checkIn)
    }

    override suspend fun reactCheckIn(
        cardId: String,
        reaction: String?,
    ) {
        record("react $cardId $reaction")
        checkIn =
            checkIn.copy(cards = checkIn.cards.map { if (it.id == cardId) it.copy(myReaction = reaction) else it })
    }

    override suspend fun extendExperiment(
        id: String,
        checkInId: String,
    ) = record("extend $id $checkInId")

    override suspend fun dateIdeas(tag: String?): DateIdeas {
        record("ideas $tag")
        return ideas.copy(ideas = ideas.ideas.filter { tag == null || tag in it.tags })
    }

    override suspend fun voteDateIdea(
        id: String,
        vote: String,
    ): Boolean {
        record("vote $id $vote")
        val match = vote == "yes" && id in partnerYes
        if (match) match(id)
        return match
    }

    /** We both said yes to it, whoever was second. */
    fun match(
        id: String,
        at: Instant = GameFixtures.now,
    ) {
        val idea = ideas.ideas.first { it.id == id }.copy(at = at)
        current = current.copy(matches = listOf(idea) + current.matches.filterNot { it.id == id })
    }

    override suspend fun saveCup(scores: Map<String, Int>): CupState {
        record("cup")
        val mine = CupResult(scores, CupRules.top3(current.ways, scores), Instant.EPOCH)
        current = current.copy(cup = current.cup.copy(mine = mine))
        holdCup?.await()
        return current.cup
    }

    override suspend fun addBucketItem(
        title: String,
        source: String,
        sourceKey: String?,
    ) {
        record("add $title $source $sourceKey")
        val item = BucketItem("b${current.bucket.size + 1}", title, source, sourceKey, createdBy = "me")
        current = current.copy(bucket = listOf(item) + current.bucket)
    }

    override suspend fun setBucketItemDone(
        id: String,
        done: Boolean,
    ) {
        record("done $id $done")
        current =
            current.copy(
                bucket =
                    current.bucket.map {
                        if (it.id == id) it.copy(doneAt = Instant.EPOCH.takeIf { done }) else it
                    },
            )
    }

    override suspend fun deleteBucketItem(id: String) {
        record("delete $id")
        current = current.copy(bucket = current.bucket.filterNot { it.id == id })
    }

    override suspend fun thread(cardId: String): List<ThreadMessage> {
        error?.let { throw it }
        return threads[cardId].orEmpty()
    }

    override suspend fun postMessage(
        cardId: String,
        authorId: String,
        body: String,
    ): ThreadMessage {
        record("post $cardId $body")
        val message = ThreadMessage("m${calls.size}", cardId, authorId, body, Instant.EPOCH)
        threads[cardId] = threads[cardId].orEmpty() + message
        return message
    }

    override suspend fun markThreadRead(cardId: String) = record("read $cardId")
}
