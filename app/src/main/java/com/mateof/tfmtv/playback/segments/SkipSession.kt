package com.mateof.tfmtv.playback.segments

data class SkipOffer(val segment: Segment, val action: SkipAction)

class SkipSession(private val segments: MediaSegments = MediaSegments()) {

    private var dismissed: Segment? = null
    private val automatic = mutableSetOf<Segment>()

    fun offer(positionMs: Long, hasNext: Boolean): SkipOffer? {
        val segment = segments.at(positionMs)
        if (segment != dismissed) dismissed = null
        if (segment == null || segment == dismissed) return null
        return segments.actionFor(segment, hasNext)?.let { SkipOffer(segment, it) }
    }

    fun dismiss(offer: SkipOffer) {
        dismissed = offer.segment
    }

    fun takeAutomatic(offer: SkipOffer): Boolean = automatic.add(offer.segment)

    fun reachedCredits(positionMs: Long): Boolean = segments.reachedCredits(positionMs)
}
