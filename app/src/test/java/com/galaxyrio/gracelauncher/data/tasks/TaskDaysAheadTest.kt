package com.galaxyrio.gracelauncher.data.tasks

import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class TaskDaysAheadTest {
    private val now = Instant.parse("2026-12-05T10:00:00Z")
    private val tasks = listOf(
        TaskItem(1, "Undated"),
        TaskItem(2, "Today", dueAt = Instant.parse("2026-12-05T18:00:00Z")),
        TaskItem(3, "In three days", dueAt = Instant.parse("2026-12-08T00:00:00Z"), dueAllDay = true),
        TaskItem(4, "Next month", dueAt = Instant.parse("2027-01-05T09:00:00Z")),
    )

    private fun visibleIds(daysAhead: Int?) =
        visibleTaskItems(tasks, zone = ZoneOffset.UTC, now = now, daysAhead = daysAhead).map { it.id }.toSet()

    @Test fun tasksFollowTheCalendarReadAheadWindow() {
        assertEquals(setOf(1L, 2L), visibleIds(0))
        assertEquals(setOf(1L, 2L, 3L), visibleIds(3))
        assertEquals(setOf(1L, 2L, 3L, 4L), visibleIds(null))
    }
}
