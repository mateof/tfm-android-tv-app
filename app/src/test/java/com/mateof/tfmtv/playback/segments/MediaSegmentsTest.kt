package com.mateof.tfmtv.playback.segments

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaSegmentsTest {

    private val duration = 2_901_000L

    private fun intro(start: Long?, end: Long?, confidence: Double? = 0.85) = SourceSegment(SegmentType.INTRO, start, end, confidence)
    private fun credits(start: Long?, end: Long?, confidence: Double? = 0.85) = SourceSegment(SegmentType.CREDITS, start, end, confidence)
    private fun of(vararg segments: SourceSegment, version: Long? = duration, video: Long = duration) =
        MediaSegments.of(SourceSegments(version, segments.toList()), video)

    @Test
    fun `the start of a segment is inside and its end is outside`() {
        val s = of(intro(314_499, 331_126))
        assertNull(s.at(314_498))
        assertEquals(SegmentType.INTRO, s.at(314_499)?.type)
        assertEquals(SegmentType.INTRO, s.at(331_125)?.type)
        assertNull(s.at(331_126))
    }

    @Test
    fun `an intro without start begins with the video`() {
        assertEquals(Segment(SegmentType.INTRO, 0, 40_500), of(intro(null, 40_500)).at(0))
    }

    @Test
    fun `credits without end last until the end of the video`() {
        assertEquals(Segment(SegmentType.CREDITS, 2_848_809, duration), of(credits(2_848_809, null)).at(2_900_000))
    }

    @Test
    fun `an intro without end and credits without start are ignored`() {
        assertTrue(of(intro(10_000, null), credits(null, 2_900_000)).all.isEmpty())
    }

    @Test
    fun `an empty or inverted segment is ignored`() {
        assertTrue(of(intro(0, 0), intro(50_000, 20_000)).all.isEmpty())
    }

    @Test
    fun `credits in the first half of the video are not believed`() {
        assertTrue(of(credits(120_000, 180_000)).all.isEmpty())
    }

    @Test
    fun `a segment never goes past the end of the video`() {
        assertEquals(duration, of(credits(2_848_809, duration + 20_000)).all.single().endMs)
    }

    @Test
    fun `nothing is offered when the data is of another cut`() {
        val data = arrayOf(intro(314_499, 331_126))
        assertTrue(of(*data, video = duration - 30_001).all.isEmpty())
        assertTrue(of(*data, video = duration + 30_001).all.isEmpty())
        assertEquals(1, of(*data, video = duration - 30_000).all.size)
    }

    @Test
    fun `nothing is offered when either duration is unknown`() {
        assertTrue(of(intro(0, 40_000), version = null).all.isEmpty())
        assertTrue(of(intro(0, 40_000), version = 0).all.isEmpty())
        assertTrue(of(intro(0, 40_000), video = 0).all.isEmpty())
    }

    @Test
    fun `segments below the minimum confidence are ignored`() {
        assertTrue(of(intro(0, 40_000, confidence = 0.29)).all.isEmpty())
        assertEquals(1, of(intro(0, 40_000, confidence = 0.3)).all.size)
    }

    @Test
    fun `a source that does not grade its segments is believed`() {
        assertEquals(1, of(intro(0, 40_000, confidence = null)).all.size)
    }

    @Test
    fun `overlapping segments of a type are one`() {
        assertEquals(
            listOf(Segment(SegmentType.INTRO, 10_000, 60_000)),
            of(intro(30_000, 60_000), intro(10_000, 40_000)).all
        )
    }

    @Test
    fun `credits lead to the next episode when there is one`() {
        val s = of(credits(2_848_809, null))
        assertEquals(SkipAction.NEXT_EPISODE, s.actionFor(s.all.single(), hasNext = true))
    }

    @Test
    fun `credits up to the end offer nothing without a next episode`() {
        val s = of(credits(2_848_809, null))
        assertNull(s.actionFor(s.all.single(), hasNext = false))
    }

    @Test
    fun `credits can be skipped when a scene comes after them`() {
        val s = of(credits(7_039_000, 7_512_000), credits(7_546_000, 7_561_000), version = 7_561_792, video = 7_561_792)
        assertEquals(SkipAction.CREDITS, s.actionFor(s.all[0], hasNext = false))
        assertNull(s.actionFor(s.all[1], hasNext = false))
    }

    @Test
    fun `credits that close their version close a slightly longer video too`() {
        val s = of(credits(2_848_809, 2_901_000), version = 2_901_000, video = 2_925_000)
        assertEquals(2_925_000L, s.all.single().endMs)
        assertNull(s.actionFor(s.all.single(), hasNext = false))
    }

    @Test
    fun `more credits are not content left to see`() {
        val s = of(credits(7_039_000, 7_512_000), credits(7_513_000, 7_561_000), version = 7_561_792, video = 7_561_792)
        assertNull(s.actionFor(s.all[0], hasNext = false))
    }

    @Test
    fun `an intro is skipped whether or not there is a next episode`() {
        val s = of(intro(0, 40_000))
        assertEquals(SkipAction.INTRO, s.actionFor(s.all.single(), hasNext = true))
        assertEquals(SkipAction.INTRO, s.actionFor(s.all.single(), hasNext = false))
    }

    @Test
    fun `an episode left in the credits counts as reached them, before does not`() {
        val s = of(intro(0, 40_000), credits(2_848_809, null))
        assertFalse(s.reachedCredits(2_848_808))
        assertTrue(s.reachedCredits(2_848_809))
        assertFalse(MediaSegments().reachedCredits(2_900_000))
    }
}
