package com.hypergrapher.flove.core.model.games

/** Something I did in a round that the server has not confirmed yet (it waits in Room, oldest first). */
data class PendingTurn(
    val roundId: String,
    val action: Action,
    val promptId: String? = null,
    val role: String? = null,
    val value: GameValue? = null,
    val growth: GrowthWish? = null,
) {
    enum class Action { Answer, Pass, Growth, Finish }
}

/** Shows my waiting answers as if they had arrived: the phone never waits for the network between two cards. */
object PendingAnswers {
    fun apply(
        round: GameRound,
        pending: List<PendingTurn>,
    ): GameRound = pending.filter { it.roundId == round.card.id }.fold(round, ::applyOne)

    private fun applyOne(
        round: GameRound,
        turn: PendingTurn,
    ): GameRound {
        if (turn.action == PendingTurn.Action.Finish) {
            val now = round.card.myFinishedAt ?: round.card.createdAt
            return round.copy(card = round.card.copy(myFinishedAt = now))
        }
        if (turn.action == PendingTurn.Action.Growth) {
            val growth = (round.body.growth ?: Growth()).copy(mine = turn.growth)
            return round.copy(body = round.body.copy(growth = growth))
        }
        val answer = GameAnswer(value = turn.value, passed = turn.action == PendingTurn.Action.Pass)
        val roles = turn.role?.let(::listOf) ?: round.roles
        val prompts =
            round.prompts.map { p ->
                if (p.id == turn.promptId) p.copy(mine = p.mine + roles.associateWith { answer }) else p
            }
        val next = round.copy(body = round.body.copy(prompts = prompts))
        return next.copy(card = next.card.copy(myDone = RoundRules.doneCount(next)))
    }
}
