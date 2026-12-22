package com.hypergrapher.flove.feature.calendar

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.hypergrapher.flove.core.model.nav.CalendarKey
import com.hypergrapher.flove.core.model.nav.EventEditorKey
import com.hypergrapher.flove.core.model.nav.EventKey

/**
 * The calendar screens: the calendar itself (opened from Home, the Us tile or a notification), one event's detail, and
 * the editor. The editor and the detail are pushed above the calendar, so saving or closing returns to it.
 */
fun EntryProviderScope<NavKey>.calendarEntries(
    onBack: () -> Unit,
    onOpenEditor: (EventEditorKey) -> Unit,
    onOpenEvent: (eventId: String, day: String) -> Unit,
) {
    entry<CalendarKey> {
        CalendarRoute(
            onBack = onBack,
            onAdd = { onOpenEditor(EventEditorKey()) },
            onOpenEvent = { id, day -> onOpenEvent(id, day.toString()) },
        )
    }
    entry<EventKey> { key ->
        EventRoute(
            eventId = key.eventId,
            occurrence = key.occurrence,
            onBack = onBack,
            onEdit = { id -> onOpenEditor(EventEditorKey(eventId = id)) },
        )
    }
    entry<EventEditorKey> { key ->
        EventEditorRoute(
            eventId = key.eventId,
            presetKind = key.presetKind,
            presetTogether = key.presetTogether,
            presetNotes = key.presetNotes,
            presetTitle = key.presetTitle,
            onBack = onBack,
        )
    }
}
