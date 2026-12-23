package com.hypergrapher.flove.feature.extras

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.hypergrapher.flove.core.model.nav.BucketListKey
import com.hypergrapher.flove.core.model.nav.CheckInKey
import com.hypergrapher.flove.core.model.nav.CupKey
import com.hypergrapher.flove.core.model.nav.DateIdeasKey
import com.hypergrapher.flove.core.model.nav.RepairGuideKey

/** Where the extras lead. */
data class ExtrasRoutes(
    val onBack: () -> Unit = {},
    /** Plans something we both want: its title, and what it is for the notes. */
    val onPlan: (title: String, notes: String) -> Unit = { _, _ -> },
    val onLearned: () -> Unit = {},
    val onPremium: () -> Unit = {},
)

/** The weekly check-in, date ideas, What fills your cup, the bucket list and the repair guide (M16). */
fun EntryProviderScope<NavKey>.extrasEntries(routes: ExtrasRoutes) {
    entry<CheckInKey> { key -> CheckInRoute(key.checkInId, key.cardId, routes) }
    entry<DateIdeasKey> { key -> DateIdeasRoute(key.matches, routes) }
    entry<CupKey> { CupRoute(routes) }
    entry<BucketListKey> { BucketListRoute(routes) }
    entry<RepairGuideKey> { RepairGuideRoute(routes) }
}
