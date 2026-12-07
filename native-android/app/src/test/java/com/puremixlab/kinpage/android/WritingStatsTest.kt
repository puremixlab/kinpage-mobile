package com.puremixlab.kinpage.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneOffset

class WritingStatsTest {
    private val zone = ZoneOffset.UTC

    private fun epoch(date: LocalDate): Long = date.atStartOfDay(zone).toInstant().toEpochMilli()

    @Test
    fun computesStreakCalendarAndBadges() {
        val today = LocalDate.of(2026, 12, 6) // Sunday
        val drafts = listOf(
            Draft(
                id = "1",
                title = "Day 1",
                content = "a".repeat(600),
                photo = null,
                updatedAt = epoch(today.minusDays(2)),
                siteName = null,
                publishedAt = null,
                locked = false,
            ),
            Draft(
                id = "2",
                title = "Day 2",
                content = "b".repeat(500),
                photo = "base64photo",
                updatedAt = epoch(today.minusDays(1)),
                siteName = "My Blog",
                publishedAt = epoch(today.minusDays(1)),
                locked = true,
            ),
            Draft(
                id = "3",
                title = "Today",
                content = "c".repeat(120),
                photo = null,
                updatedAt = epoch(today),
                siteName = null,
                publishedAt = null,
                locked = false,
            ),
        )

        val stats = computeWritingStats(drafts, today = today, zone = zone)
        assertEquals(1220, stats.totalChars)
        assertEquals(3, stats.totalDrafts)
        assertEquals(1, stats.publishedCount)
        assertEquals(3, stats.activeDaysCount)
        assertEquals(3, stats.currentStreak)
        assertEquals(35, stats.calendar.size)
        assertEquals(DayOfWeek.MONDAY, stats.calendar.first().date.dayOfWeek)
        assertEquals(DayOfWeek.SUNDAY, stats.calendar.last().date.dayOfWeek)
        assertTrue(stats.calendar.last().isToday)
        assertTrue(stats.calendar.last().hasEntry)

        val byId = stats.badges.associateBy(WritingBadge::id)
        assertTrue(byId.getValue(BadgeId.FirstDraft).unlocked)
        assertTrue(byId.getValue(BadgeId.ThousandChars).unlocked)
        assertTrue(byId.getValue(BadgeId.ThreeDayStreak).unlocked)
        assertFalse(byId.getValue(BadgeId.SevenDayStreak).unlocked)
        assertTrue(byId.getValue(BadgeId.VisualStory).unlocked)
        assertTrue(byId.getValue(BadgeId.FirstPublish).unlocked)
        assertEquals(5, stats.unlockedCount)
    }

    @Test
    fun emptyDraftsProduceZeroStatsAndZeroUnlockedBadges() {
        val today = LocalDate.of(2026, 12, 6)
        val stats = computeWritingStats(emptyList(), today = today, zone = zone)
        assertEquals(0, stats.totalChars)
        assertEquals(0, stats.currentStreak)
        assertEquals(0, stats.unlockedCount)
        assertEquals(35, stats.calendar.size)
        assertTrue(stats.calendar.none(CalendarDayCell::hasEntry))
    }
}
