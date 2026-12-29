package com.mateof.tfmtv.playback.segments

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SkipSessionTest {

    private val intro = Segment(SegmentType.INTRO, 10_000, 40_000)
    private val credits = Segment(SegmentType.CREDITS, 80_000, 100_000)
    private val session = SkipSession(MediaSegments(100_000, listOf(intro, credits)))

    @Test
    fun `the button is offered only inside the segment`() {
        assertNull(session.offer(9_999, false))
        assertEquals(SkipOffer(intro, SkipAction.INTRO), session.offer(10_000, false))
        assertNull(session.offer(40_000, false))
    }

    @Test
    fun `without data nothing is offered`() {
        assertNull(SkipSession().offer(20_000, true))
        assertFalse(SkipSession().reachedCredits(99_000))
    }

    @Test
    fun `a dismissed button stays away until the segment is left`() {
        session.dismiss(session.offer(12_000, false)!!)
        assertNull(session.offer(13_000, false))
        assertNull(session.offer(39_999, false))
        assertNull(session.offer(41_000, false))
        assertEquals(SkipAction.INTRO, session.offer(12_000, false)?.action)
    }

    @Test
    fun `the automatic skip happens once and going back offers the button instead`() {
        assertTrue(session.takeAutomatic(session.offer(10_000, false)!!))
        val back = session.offer(12_000, false)!!
        assertFalse(session.takeAutomatic(back))
        assertEquals(SkipAction.INTRO, back.action)
    }

    @Test
    fun `skipping the intro automatically does not use up the credits`() {
        session.takeAutomatic(session.offer(10_000, true)!!)
        assertTrue(session.takeAutomatic(session.offer(85_000, true)!!))
    }
}
