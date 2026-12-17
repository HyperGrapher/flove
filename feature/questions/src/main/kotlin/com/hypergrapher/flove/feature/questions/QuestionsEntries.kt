package com.hypergrapher.flove.feature.questions

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.hypergrapher.flove.core.model.nav.QuestionsKey
import com.hypergrapher.flove.core.model.nav.RevealKey

/** Registers the Questions and Reveal destinations; both are pushed on top of Home. */
fun EntryProviderScope<NavKey>.questionsEntries(
    onBack: () -> Unit,
    onOpenReveal: (String) -> Unit,
) {
    entry<QuestionsKey> { QuestionsRoute(onBack = onBack, onOpenReveal = onOpenReveal) }
    entry<RevealKey> { key -> RevealRoute(itemId = key.itemId, onBack = onBack) }
}
