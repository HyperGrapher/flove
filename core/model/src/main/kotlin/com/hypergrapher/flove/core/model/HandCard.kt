package com.hypergrapher.flove.core.model

/** One of today's questions in the hand of cards: its kind and which of us answered it. */
data class HandCard(
    val kind: QuestionKind,
    val mine: Boolean = false,
    val theirs: Boolean = false,
) {
    val open: Boolean get() = mine && theirs
}
