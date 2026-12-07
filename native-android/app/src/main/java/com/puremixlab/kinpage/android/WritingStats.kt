package com.puremixlab.kinpage.android

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

internal data class CalendarDayCell(
    val date: LocalDate,
    val count: Int,
    val isToday: Boolean,
    val isFuture: Boolean,
) {
    val hasEntry: Boolean get() = count > 0
}

internal enum class BadgeId {
    FirstDraft,
    ThousandChars,
    ThreeDayStreak,
    SevenDayStreak,
    VisualStory,
    FirstPublish,
}

internal data class WritingBadge(
    val id: BadgeId,
    val titleZh: String,
    val titleEn: String,
    val descZh: String,
    val descEn: String,
    val progress: Float,
    val progressTextZh: String,
    val progressTextEn: String,
    val unlocked: Boolean,
)

internal data class WritingStats(
    val totalChars: Int,
    val totalDrafts: Int,
    val publishedCount: Int,
    val activeDaysCount: Int,
    val currentStreak: Int,
    val calendar: List<CalendarDayCell>,
    val badges: List<WritingBadge>,
) {
    val unlockedCount: Int get() = badges.count { it.unlocked }
}

internal fun computeWritingStats(
    drafts: List<Draft>,
    today: LocalDate = LocalDate.now(),
    zone: ZoneId = ZoneId.systemDefault(),
): WritingStats {
    val totalDrafts = drafts.size
    val totalChars = drafts.sumOf { maxOf(it.charCount, it.content.trim().length) }
    val publishedCount = drafts.count { it.publishedAt != null }
    val photoCount = drafts.count { it.hasPhoto || it.photo != null }

    val countsByDate = mutableMapOf<LocalDate, Int>()
    for (draft in drafts) {
        val updatedDate = Instant.ofEpochMilli(draft.updatedAt).atZone(zone).toLocalDate()
        countsByDate[updatedDate] = (countsByDate[updatedDate] ?: 0) + 1
        draft.publishedAt?.let { pubAt ->
            val pubDate = Instant.ofEpochMilli(pubAt).atZone(zone).toLocalDate()
            if (pubDate != updatedDate) {
                countsByDate[pubDate] = (countsByDate[pubDate] ?: 0) + 1
            }
        }
    }

    val activeDates = countsByDate.keys
    val streakStart = when {
        today in activeDates -> today
        today.minusDays(1) in activeDates -> today.minusDays(1)
        else -> null
    }
    var currentStreak = 0
    if (streakStart != null) {
        var cursor: LocalDate = streakStart
        while (cursor in activeDates) {
            currentStreak++
            cursor = cursor.minusDays(1)
        }
    }

    val endSunday = today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))
    val startMonday = endSunday.minusDays(34)
    val calendar = (0L..34L).map { offset ->
        val date = startMonday.plusDays(offset)
        CalendarDayCell(
            date = date,
            count = countsByDate[date] ?: 0,
            isToday = date == today,
            isFuture = date.isAfter(today),
        )
    }

    val badges = listOf(
        WritingBadge(
            id = BadgeId.FirstDraft,
            titleZh = "初笔启程",
            titleEn = "First Draft",
            descZh = "在手机上写下第 1 篇草稿",
            descEn = "Create your first draft on this phone",
            progress = (totalDrafts.coerceAtMost(1)).toFloat(),
            progressTextZh = "${totalDrafts.coerceAtMost(1)}/1 篇",
            progressTextEn = "${totalDrafts.coerceAtMost(1)}/1",
            unlocked = totalDrafts >= 1,
        ),
        WritingBadge(
            id = BadgeId.ThousandChars,
            titleZh = "千字笔耕",
            titleEn = "1K Words",
            descZh = "累计写作达到 1,000 字",
            descEn = "Reach 1,000 characters written",
            progress = (totalChars / 1000f).coerceIn(0f, 1f),
            progressTextZh = "${totalChars.coerceAtMost(1000)}/1000 字",
            progressTextEn = "${totalChars.coerceAtMost(1000)}/1000",
            unlocked = totalChars >= 1000,
        ),
        WritingBadge(
            id = BadgeId.ThreeDayStreak,
            titleZh = "连写三日",
            titleEn = "3-Day Streak",
            descZh = "连续 3 天保持写作记录",
            descEn = "Write for 3 consecutive days",
            progress = (currentStreak / 3f).coerceIn(0f, 1f),
            progressTextZh = "${currentStreak.coerceAtMost(3)}/3 天",
            progressTextEn = "${currentStreak.coerceAtMost(3)}/3d",
            unlocked = currentStreak >= 3,
        ),
        WritingBadge(
            id = BadgeId.SevenDayStreak,
            titleZh = "一周不辍",
            titleEn = "7-Day Streak",
            descZh = "连续 7 天保持写作习惯",
            descEn = "Write for 7 consecutive days",
            progress = (currentStreak / 7f).coerceIn(0f, 1f),
            progressTextZh = "${currentStreak.coerceAtMost(7)}/7 天",
            progressTextEn = "${currentStreak.coerceAtMost(7)}/7d",
            unlocked = currentStreak >= 7,
        ),
        WritingBadge(
            id = BadgeId.VisualStory,
            titleZh = "图文并茂",
            titleEn = "Visual Story",
            descZh = "为至少 1 篇文章配上照片",
            descEn = "Attach a photo to at least 1 draft",
            progress = (photoCount.coerceAtMost(1)).toFloat(),
            progressTextZh = "${photoCount.coerceAtMost(1)}/1 张",
            progressTextEn = "${photoCount.coerceAtMost(1)}/1",
            unlocked = photoCount >= 1,
        ),
        WritingBadge(
            id = BadgeId.FirstPublish,
            titleZh = "首次发布",
            titleEn = "Published",
            descZh = "通过桌面端成功发布第 1 篇文章",
            descEn = "Publish your first article via desktop",
            progress = (publishedCount.coerceAtMost(1)).toFloat(),
            progressTextZh = "${publishedCount.coerceAtMost(1)}/1 篇",
            progressTextEn = "${publishedCount.coerceAtMost(1)}/1",
            unlocked = publishedCount >= 1,
        ),
    )

    return WritingStats(
        totalChars = totalChars,
        totalDrafts = totalDrafts,
        publishedCount = publishedCount,
        activeDaysCount = activeDates.size,
        currentStreak = currentStreak,
        calendar = calendar,
        badges = badges,
    )
}
