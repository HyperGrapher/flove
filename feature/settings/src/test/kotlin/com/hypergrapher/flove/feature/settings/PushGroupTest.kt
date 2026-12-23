package com.hypergrapher.flove.feature.settings

import com.hypergrapher.flove.core.model.PushTypes
import org.junit.Assert.assertEquals
import org.junit.Test

class PushGroupTest {
    @Test
    fun everySwitchableTypeIsInExactlyOneGroup() {
        assertEquals(PushTypes.switchable.sorted(), PushGroup.entries.flatMap { it.types }.sorted())
    }
}
