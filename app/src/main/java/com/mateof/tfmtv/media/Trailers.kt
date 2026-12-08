package com.mateof.tfmtv.media

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.mateof.tfmtv.data.model.VideoDto
import com.mateof.tfmtv.data.prefs.TrailerPlayer

/**
 * Trailers of a title. The app speaks Spanish, so Spanish ones first, then
 * English, then whatever there is. Depending on the setting they play in
 * SmartTube, in the YouTube app or in the app's own embedded player.
 */
object Trailers {
    private val TYPES = listOf("Trailer", "Teaser")
    private val LANGUAGES = listOf("es", "en")

    /** SmartTube's stable, beta and F-Droid builds, and the package names it had before. */
    val SMARTTUBE_PACKAGES = listOf(
        "org.smarttube.stable",
        "org.smarttube.beta",
        "app.smarttube.fdroid",
        "app.smarttube",
        "com.teamsmart.videomanager.tv",
        "com.liskovsoft.smarttubetv.beta",
        "com.liskovsoft.smarttubetv"
    )

    /** YouTube for Android TV, YouTube on Fire TV and the phone app. */
    val YOUTUBE_PACKAGES = listOf(
        "com.google.android.youtube.tv",
        "com.amazon.firetv.youtube",
        "com.google.android.youtube"
    )

    /** One way of playing a trailer, tried in order until one works. */
    sealed interface Step {
        /** Hand [uri] to [packageName], or to whatever opens it when null. */
        data class App(val uri: String, val packageName: String? = null) : Step
        /** The embedded player of this app. */
        data object Internal : Step
    }

    enum class Outcome { OPENED, INTERNAL, NONE }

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

    fun isYouTube(video: VideoDto) = video.site.equals("YouTube", ignoreCase = true) && video.key.isNotBlank()

    fun watchUrl(video: VideoDto): String =
        if (isYouTube(video)) "https://www.youtube.com/watch?v=${video.key}" else video.watchUrl

    /**
     * What to try, in order. Every app is asked by package name: on Fire TV nothing
     * hands a YouTube link to SmartTube on its own. When no app is there, the
     * embedded player takes over; it only knows YouTube.
     */
    fun plan(video: VideoDto, player: TrailerPlayer): List<Step> {
        if (!isYouTube(video)) return listOfNotNull(video.watchUrl.takeIf { it.isNotBlank() }?.let { Step.App(it) })
        val web = watchUrl(video)
        val smartTube = SMARTTUBE_PACKAGES.map { Step.App(web, it) }
        val youTube = YOUTUBE_PACKAGES.flatMap { listOf(Step.App("vnd.youtube:${video.key}", it), Step.App(web, it)) }
        return when (player) {
            TrailerPlayer.AUTO -> smartTube + youTube + Step.Internal
            TrailerPlayer.SMARTTUBE -> smartTube + Step.Internal
            TrailerPlayer.YOUTUBE -> youTube + Step.App("vnd.youtube:${video.key}") + Step.Internal
            TrailerPlayer.INTERNAL -> listOf(Step.Internal)
        }
    }

    /**
     * Opens the trailer in the first app of the [plan] that is there.
     * [Outcome.INTERNAL] asks the caller to show the embedded player.
     */
    fun open(context: Context, video: VideoDto, player: TrailerPlayer): Outcome {
        for (step in plan(video, player)) {
            when (step) {
                Step.Internal -> return Outcome.INTERNAL
                is Step.App -> if (start(context, step)) return Outcome.OPENED
            }
        }
        return Outcome.NONE
    }

    /** Outside the app, whatever the setting says: from the embedded player when YouTube refuses to play there. */
    fun openOutside(context: Context, video: VideoDto): Boolean =
        plan(video, TrailerPlayer.AUTO).filterIsInstance<Step.App>().plus(Step.App(watchUrl(video)))
            .any { start(context, it) }

    private fun start(context: Context, step: Step.App): Boolean = try {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(step.uri)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        step.packageName?.let(intent::setPackage)
        context.startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }
}
