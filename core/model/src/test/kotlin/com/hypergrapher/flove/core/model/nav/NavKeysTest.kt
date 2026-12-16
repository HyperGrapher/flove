package com.hypergrapher.flove.core.model.nav

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class NavKeysTest {
    @Test
    fun fiveTabsStartWithHome() {
        assertEquals(5, TopLevelKeys.size)
        assertEquals(HomeKey, TopLevelKeys.first())
    }

    @Test
    fun keysSerialize() {
        assertEquals("{}", Json.encodeToString(HomeKey.serializer(), HomeKey))
    }
}
