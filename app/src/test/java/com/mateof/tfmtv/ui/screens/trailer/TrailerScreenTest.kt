package com.mateof.tfmtv.ui.screens.trailer

import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.PlayerConstants.PlayerError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class TrailerScreenTest {

    @Test fun `jumps stay inside the trailer`() {
        assertEquals(0f, seekTarget(4f, 120f, -TRAILER_STEP_SECONDS))
        assertEquals(40f, seekTarget(30f, 120f, TRAILER_STEP_SECONDS))
        assertEquals(119f, seekTarget(115f, 120f, TRAILER_STEP_SECONDS))
        // Before the length is known it only stops at the start
        assertEquals(15f, seekTarget(5f, 0f, TRAILER_STEP_SECONDS))
    }

    @Test fun `errors say why`() {
        assertEquals("Este tráiler sólo se puede ver en YouTube.", trailerErrorText(PlayerError.VIDEO_NOT_PLAYABLE_IN_EMBEDDED_PLAYER))
        assertNotEquals(trailerErrorText(PlayerError.VIDEO_NOT_FOUND), trailerErrorText(PlayerError.UNKNOWN))
    }
}
