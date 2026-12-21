package com.hypergrapher.flove.feature.letters

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.hypergrapher.flove.core.model.nav.LetterKey
import com.hypergrapher.flove.core.model.nav.LetterWriterKey
import com.hypergrapher.flove.core.model.nav.LettersKey

/**
 * The letters screens: the list (pushed from Us), one letter, and the Writer. The Writer and the letter view are pushed
 * above the list, so sealing or leaving returns to it.
 */
fun EntryProviderScope<NavKey>.letterEntries(
    onBack: () -> Unit,
    onOpenLetter: (String) -> Unit,
    onOpenWriter: (occasion: String?, letterId: String?) -> Unit,
    onOpenPremium: () -> Unit,
) {
    entry<LettersKey> {
        LettersRoute(onBack = onBack, onOpenLetter = onOpenLetter, onOpenWriter = onOpenWriter)
    }
    entry<LetterKey> { key ->
        LetterViewRoute(letterId = key.letterId, onBack = onBack)
    }
    entry<LetterWriterKey> { key ->
        LetterWriterRoute(
            occasion = key.occasion,
            letterId = key.letterId,
            onBack = onBack,
            onOpenPremium = onOpenPremium,
        )
    }
}
