package com.hypergrapher.flove.feature.location

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.hypergrapher.flove.core.model.nav.LocationKey
import com.hypergrapher.flove.core.model.nav.LocationMapKey
import com.hypergrapher.flove.core.model.nav.PlaceEditorKey

/** Location and places (M20): both of us say yes, the map, and a place. */
fun EntryProviderScope<NavKey>.locationEntries(
    onBack: () -> Unit,
    onOpenLocation: () -> Unit,
    onOpenMap: () -> Unit,
    onOpenPlace: (placeId: String?) -> Unit,
    onOpenPremium: () -> Unit,
) {
    entry<LocationKey> {
        LocationRoute(
            onBack = onBack,
            onOpenMap = onOpenMap,
            onOpenPlace = onOpenPlace,
            onOpenPremium = onOpenPremium,
        )
    }
    entry<LocationMapKey> { MapRoute(onBack = onBack, onOpenLocation = onOpenLocation) }
    entry<PlaceEditorKey> { key -> PlaceEditorRoute(key.placeId, onBack = onBack) }
}
