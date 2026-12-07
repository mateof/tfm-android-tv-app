package com.mateof.tfmtv.media

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.mateof.tfmtv.data.model.VideoDto

/**
 * Trailers of a title. The app speaks Spanish, so Spanish ones first, then
 * English, then whatever there is. They play in the YouTube (or Vimeo) app of
 * the TV: an embedded web player is a poor fit for the remote.
 */
object Trailers {
    private val TYPES = listOf("Trailer", "Teaser")
    private val LANGUAGES = listOf("es", "en")

    /** Official before unofficial, trailers before teasers, newest first; from the first language that has any. */
    fun pick(videos: List<VideoDto>): List<VideoDto> {
        val usable = videos.filter { it.type in TYPES && it.key.isNotBlank() }
        val order = compareByDescending<VideoDto> { it.official }
            .thenBy { TYPES.indexOf(it.type) }
            .thenByDescending { it.publishedAt.orEmpty() }
        for (lang in LANGUAGES) {
            val found = usable.filter { it.language == lang }
            if (found.isNotEmpty()) return found.sortedWith(order)
        }
        return usable.sortedWith(order)
    }

    /** "Tráiler 1 · Oficial · Inglés", for a list to choose from. */
    fun label(video: VideoDto, index: Int): String = listOfNotNull(
        "${if (video.type == "Teaser") "Avance" else "Tráiler"} ${index + 1}",
        "Oficial".takeIf { video.official },
        when (video.language) {
            "es" -> "Español"
            "en" -> "Inglés"
            null -> null
            else -> video.language.uppercase()
        }
    ).joinToString(" · ")

    /** Opens the trailer in the app of its site, else in whatever opens the link. False when nothing can. */
    fun open(context: Context, video: VideoDto): Boolean {
        val candidates = buildList {
            if (video.site == "YouTube") add(Uri.parse("vnd.youtube:${video.key}"))
            if (video.watchUrl.isNotBlank()) add(Uri.parse(video.watchUrl))
        }
        for (uri in candidates) {
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return true
            } catch (_: ActivityNotFoundException) {
            } catch (_: SecurityException) {
            }
        }
        return false
    }
}
