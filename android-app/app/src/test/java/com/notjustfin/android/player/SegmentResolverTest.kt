package com.notjustfin.android.player

import com.notjustfin.android.data.ChapterInfo
import com.notjustfin.android.data.MediaSegmentInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SegmentResolverTest {

    private fun secondsToTicks(seconds: Long): Long = seconds * 10_000_000L

    @Test
    fun serverSegmentsTakePriorityOverChaptersAndSortByStart() {
        val serverSegments = listOf(
            MediaSegmentInfo(
                id = "seg-outro",
                rawType = "Outro",
                startTicks = secondsToTicks(2500),
                endTicks = secondsToTicks(2620)
            ),
            MediaSegmentInfo(
                id = "seg-short",
                rawType = "Intro",
                startTicks = secondsToTicks(10),
                endTicks = secondsToTicks(12) // <= 3s, should be filtered
            ),
            MediaSegmentInfo(
                id = "seg-unknown",
                rawType = "Commercial",
                startTicks = secondsToTicks(500),
                endTicks = secondsToTicks(560)
            ),
            MediaSegmentInfo(
                id = "seg-intro",
                rawType = "Intro",
                startTicks = secondsToTicks(30),
                endTicks = secondsToTicks(115)
            ),
            MediaSegmentInfo(
                id = "seg-recap",
                rawType = "Recap",
                startTicks = secondsToTicks(0),
                endTicks = secondsToTicks(28)
            )
        )
        val chapters = listOf(
            ChapterInfo(name = "Intro", startPositionTicks = secondsToTicks(100)),
            ChapterInfo(name = "Part 1", startPositionTicks = secondsToTicks(190))
        )

        val resolved = SegmentResolver.resolve(
            serverSegments = serverSegments,
            chapters = chapters,
            durationMs = 2_700_000L
        )

        assertEquals(3, resolved.size)
        assertEquals(SkipSegment(SkipSegmentType.RECAP, 0L, 28_000L), resolved[0])
        assertEquals(SkipSegment(SkipSegmentType.INTRO, 30_000L, 115_000L), resolved[1])
        assertEquals(SkipSegment(SkipSegmentType.OUTRO, 2_500_000L, 2_620_000L), resolved[2])
    }

    @Test
    fun chapterFallbackDetectsRecapIntroAndCredits() {
        val chapters = listOf(
            ChapterInfo(name = "End Credits", startPositionTicks = secondsToTicks(2550)),
            ChapterInfo(name = "Previously On", startPositionTicks = secondsToTicks(0)),
            ChapterInfo(name = "Opening Theme", startPositionTicks = secondsToTicks(40)),
            ChapterInfo(name = "Chapter 1: Awakening", startPositionTicks = secondsToTicks(130))
        )

        val resolved = SegmentResolver.resolve(
            serverSegments = emptyList(),
            chapters = chapters,
            durationMs = 2_670_000L
        )

        assertEquals(3, resolved.size)
        assertEquals(SkipSegment(SkipSegmentType.RECAP, 0L, 40_000L), resolved[0])
        assertEquals(SkipSegment(SkipSegmentType.INTRO, 40_000L, 130_000L), resolved[1])
        assertEquals(SkipSegment(SkipSegmentType.OUTRO, 2_550_000L, 2_670_000L), resolved[2])
    }

    @Test
    fun chapterDurationGuardsExcludeTooShortAndTooLongMatches() {
        val chapters = listOf(
            ChapterInfo(name = "Intro", startPositionTicks = secondsToTicks(0)),
            ChapterInfo(name = "Opening", startPositionTicks = secondsToTicks(3)), // Intro above is 3s (<5s)
            ChapterInfo(name = "Credits", startPositionTicks = secondsToTicks(500)), // Opening above is 497s (>360s)
            ChapterInfo(name = "Epilogue", startPositionTicks = secondsToTicks(590)) // Credits is 90s (valid)
        )

        val resolved = SegmentResolver.resolve(
            serverSegments = emptyList(),
            chapters = chapters,
            durationMs = 620_000L
        )

        assertEquals(1, resolved.size)
        assertEquals(SkipSegment(SkipSegmentType.OUTRO, 500_000L, 590_000L), resolved[0])
    }

    @Test
    fun emptyInputsReturnEmptyList() {
        assertTrue(SegmentResolver.resolve(emptyList(), emptyList(), 0L).isEmpty())
    }
}
