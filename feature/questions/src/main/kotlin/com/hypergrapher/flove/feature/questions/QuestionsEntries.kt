package com.hypergrapher.flove.feature.questions

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.hypergrapher.flove.core.model.nav.QuestionHistoryKey
import com.hypergrapher.flove.core.model.nav.QuestionsKey
import com.hypergrapher.flove.core.model.nav.RevealKey
import com.hypergrapher.flove.core.premium.PremiumFeature

/** Registers the Questions, Reveal and History destinations; all are pushed on top of Home. */
fun EntryProviderScope<NavKey>.questionsEntries(
    onBack: () -> Unit,
    onOpenReveal: (String) -> Unit,
    onOpenHistory: () -> Unit,
    onOpenPremium: (PremiumFeature) -> Unit,
    onSaveAsMemory: (prefillTitle: String) -> Unit,
    onMakeDate: (question: String) -> Unit = {},
) {
    entry<QuestionsKey> { QuestionsRoute(onBack = onBack, onOpenReveal = onOpenReveal, onOpenHistory = onOpenHistory) }
    entry<RevealKey> { key ->
        RevealRoute(itemId = key.itemId, onBack = onBack, onSaveAsMemory = onSaveAsMemory, onMakeDate = onMakeDate)
    }
    entry<QuestionHistoryKey> { QuestionHistoryRoute(onBack = onBack, onOpenPremium = onOpenPremium) }
}
