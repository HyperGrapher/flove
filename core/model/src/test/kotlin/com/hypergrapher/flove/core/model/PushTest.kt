package com.hypergrapher.flove.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenLinksTest {
    @Test
    fun `a question link opens that question`() {
        assertEquals(OpenTarget.Question("item-7"), OpenLinks.parse("flove://open/question/item-7"))
    }

    @Test
    fun `a question link without an id opens the questions`() {
        assertEquals(OpenTarget.Questions, OpenLinks.parse("flove://open/question"))
        assertEquals(OpenTarget.Questions, OpenLinks.parse("flove://open/questions"))
    }

    @Test
    fun `home and premium links`() {
        assertEquals(OpenTarget.Home, OpenLinks.parse("flove://open/home"))
        assertEquals(OpenTarget.Premium, OpenLinks.parse("flove://open/premium"))
    }

    @Test
    fun `anything else is not an open link`() {
        assertNull(OpenLinks.parse(null))
        assertNull(OpenLinks.parse(""))
        assertNull(OpenLinks.parse("https://example.test/question/1"))
        assertNull(OpenLinks.parse("flove://invite/ABC234"))
        assertNull(OpenLinks.parse("flove://open/diary/1"))
    }
}

class NotificationPrefsTest {
    @Test
    fun `a type without a stored value is on`() {
        val prefs = NotificationPrefs()
        assertTrue(prefs.isOn(PushTypes.QUESTION_ANSWERED))
    }

    @Test
    fun `switching a type off keeps the others`() {
        val prefs = NotificationPrefs().withType(PushTypes.THREAD_MESSAGE, false)
        assertFalse(prefs.isOn(PushTypes.THREAD_MESSAGE))
        assertTrue(prefs.isOn(PushTypes.NEW_DAY))
    }

    @Test
    fun `quiet hours need both ends`() {
        assertFalse(NotificationPrefs(quietStart = 1320).quietHoursOn)
        assertTrue(NotificationPrefs(quietStart = 1320, quietEnd = 420).quietHoursOn)
    }

    // review M13 2026-12-22, H1: a reminder link carries the day of its occurrence
    @Test
    fun anEventLinkKeepsItsDay() {
        assertEquals(OpenTarget.Event("abc", "2027-03-14"), OpenLinks.parse("flove://open/event/abc/2027-03-14"))
        assertEquals(OpenTarget.Event("abc"), OpenLinks.parse("flove://open/event/abc"))
    }
}
