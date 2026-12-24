package com.hypergrapher.flove.feature.memories

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.hypergrapher.flove.core.model.nav.MemoryEditorKey
import com.hypergrapher.flove.core.model.nav.MemoryKey
import com.hypergrapher.flove.core.model.nav.MemoryPhotosKey
import com.hypergrapher.flove.core.premium.PremiumFeature

/** The screens a memory opens: its detail, the editor and the full-screen photos (pushed above the tab). */
fun EntryProviderScope<NavKey>.memoryEntries(
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    onOpenPhoto: (String, Int) -> Unit,
    onOpenPremium: (PremiumFeature) -> Unit,
) {
    entry<MemoryKey> { key ->
        MemoryDetailRoute(
            memoryId = key.memoryId,
            onBack = onBack,
            onEdit = { onEdit(key.memoryId) },
            onOpenPhoto = { index -> onOpenPhoto(key.memoryId, index) },
        )
    }
    entry<MemoryEditorKey> { key ->
        MemoryEditorRoute(
            memoryId = key.memoryId,
            prefillTitle = key.prefillTitle,
            onBack = onBack,
            onOpenPremium = onOpenPremium,
        )
    }
    entry<MemoryPhotosKey> { key ->
        MemoryPhotosRoute(memoryId = key.memoryId, startIndex = key.index, onBack = onBack)
    }
}
