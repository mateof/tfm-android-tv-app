package com.mateof.tfmtv.ui

import android.net.Uri
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.mateof.tfmtv.cast.CastPanelRequests
import com.mateof.tfmtv.data.model.ChatTopicDto
import com.mateof.tfmtv.data.model.LibraryKind
import com.mateof.tfmtv.media.PlayEvent
import com.mateof.tfmtv.ui.cast.CastPanelScreen
import com.mateof.tfmtv.ui.screens.channel.ChannelScreen
import com.mateof.tfmtv.ui.screens.channel.TopicsScreen
import com.mateof.tfmtv.ui.screens.gate.GateScreen
import com.mateof.tfmtv.ui.screens.home.HomeScreen
import com.mateof.tfmtv.ui.screens.library.IdentifyScreen
import com.mateof.tfmtv.ui.screens.library.IdentifyTarget
import com.mateof.tfmtv.ui.screens.library.LibraryCollectionScreen
import com.mateof.tfmtv.ui.screens.library.LibraryItemScreen
import com.mateof.tfmtv.ui.screens.library.LibraryPersonScreen
import com.mateof.tfmtv.ui.screens.player.PlayerScreen
import com.mateof.tfmtv.ui.screens.setup.SetupScreen
import com.mateof.tfmtv.ui.screens.trailer.TrailerScreen

object Routes {
    const val GATE = "gate"
    /** "¿Quién está viendo?"; `cancel` when opened from the app (it can go back unchanged). */
    const val PROFILES = "profiles?cancel={cancel}"
    const val SETUP = "setup"
    const val HOME = "home"
    /** [topicId] 0: the whole channel; otherwise one topic of a group with topics. */
    const val CHANNEL = "channel/{channelId}?name={name}&topicId={topicId}&topic={topic}&color={color}"
    /** The topics of a group with topics, before the messages of one of them. */
    const val TOPICS = "topics/{channelId}?name={name}"
    const val PLAYER = "player?url={url}&title={title}&channelId={channelId}&fileId={fileId}&startMs={startMs}"
    const val LIBRARY_ITEM = "library/item/{id}"
    const val LIBRARY_PERSON = "library/person/{id}"
    const val LIBRARY_COLLECTION = "library/collection/{id}"
    const val CAST = "cast"
    /** The downloads on their own: the way in when the server cannot be reached. */
    const val DOWNLOADS = "downloads"
    const val TRAILER = "trailer/{key}?title={title}"
    const val LIBRARY_IDENTIFY =
        "library/identify?channelId={channelId}&fileId={fileId}&itemId={itemId}&kind={kind}&q={q}&season={season}&episode={episode}"

    fun profiles(cancel: Boolean) = "profiles?cancel=$cancel"

    fun channel(id: Long, name: String) = "channel/$id?name=${Uri.encode(name)}"

    fun channel(id: Long, name: String, topic: ChatTopicDto) =
        "channel/$id?name=${Uri.encode(name)}&topicId=${topic.id}&topic=${Uri.encode(topic.title)}" +
            "&color=${Uri.encode(topic.color.orEmpty())}"

    fun topics(id: Long, name: String) = "topics/$id?name=${Uri.encode(name)}"

    /** [channelId]/[fileId] identify the file whose progress the player reports; 0/"" disables it. */
    fun player(url: String, title: String, channelId: Long = 0, fileId: String = "", startMs: Long = 0) =
        "player?url=${Uri.encode(url)}&title=${Uri.encode(title)}&channelId=$channelId" +
            "&fileId=${Uri.encode(fileId)}&startMs=$startMs"

    fun player(event: PlayEvent.Internal) =
        player(event.url, event.title, event.channelId, event.fileId, event.startMs)

    fun libraryItem(id: String) = "library/item/${Uri.encode(id)}"
    fun libraryPerson(id: String) = "library/person/${Uri.encode(id)}"
    fun libraryCollection(id: String) = "library/collection/${Uri.encode(id)}"
    fun trailer(key: String, title: String) = "trailer/${Uri.encode(key)}?title=${Uri.encode(title)}"

    fun identify(t: IdentifyTarget) =
        "library/identify?channelId=${t.channelId ?: 0}&fileId=${Uri.encode(t.fileId.orEmpty())}" +
            "&itemId=${Uri.encode(t.itemId.orEmpty())}&kind=${t.kind}&q=${Uri.encode(t.query)}" +
            "&season=${t.season ?: -1}&episode=${t.episode ?: -1}"
}

@Composable
fun TfmTvNavHost(modifier: Modifier = Modifier) {
    val nav: NavHostController = rememberNavController()
    val play: (PlayEvent.Internal) -> Unit = { nav.navigate(Routes.player(it)) }
    val identify: (IdentifyTarget) -> Unit = { nav.navigate(Routes.identify(it)) }
    val openCast: () -> Unit = { nav.navigate(Routes.CAST) { launchSingleTop = true } }

    // The send notification asks for the panel; it opens once the app is past setup.
    val castRequested by CastPanelRequests.pending.collectAsState()
    val entry by nav.currentBackStackEntryAsState()
    LaunchedEffect(castRequested, entry?.destination?.route) {
        val route = entry?.destination?.route ?: return@LaunchedEffect
        if (!castRequested || route == Routes.GATE || route == Routes.SETUP || route == Routes.PROFILES) return@LaunchedEffect
        CastPanelRequests.consume()
        if (route != Routes.CAST) openCast()
    }

    NavHost(
        navController = nav,
        startDestination = Routes.GATE,
        modifier = modifier,
        enterTransition = { fadeIn(tween(240)) + scaleIn(tween(260), initialScale = 0.985f) },
        exitTransition = { fadeOut(tween(160)) },
        popEnterTransition = { fadeIn(tween(220)) },
        popExitTransition = { fadeOut(tween(160)) + scaleOut(tween(200), targetScale = 0.985f) }
    ) {

        composable(Routes.GATE) {
            GateScreen(
                onSetup = { nav.navigate(Routes.SETUP) { popUpTo(Routes.GATE) { inclusive = true } } },
                onReady = { nav.navigate(Routes.HOME) { popUpTo(Routes.GATE) { inclusive = true } } },
                onDownloads = { nav.navigate(Routes.DOWNLOADS) },
                onProfiles = { nav.navigate(Routes.profiles(cancel = false)) { popUpTo(Routes.GATE) { inclusive = true } } }
            )
        }

        composable(
            Routes.PROFILES,
            arguments = listOf(navArgument("cancel") { type = NavType.BoolType; defaultValue = false })
        ) { entry ->
            val cancel = entry.arguments?.getBoolean("cancel") == true
            com.mateof.tfmtv.ui.screens.profiles.ProfilesScreen(
                // Another profile: everything starts again with what it may see.
                onDone = { nav.navigate(Routes.HOME) { popUpTo(nav.graph.id) { inclusive = true } } },
                onSignOut = { nav.navigate(Routes.SETUP) { popUpTo(nav.graph.id) { inclusive = true } } },
                onCancel = if (cancel) ({ nav.popBackStack() }) else null
            )
        }

        composable(Routes.DOWNLOADS) {
            com.mateof.tfmtv.ui.screens.downloads.DownloadsContent(
                onPlayInternal = play,
                onOpenItem = { nav.navigate(Routes.libraryItem(it)) }
            )
        }

        composable(Routes.SETUP) {
            SetupScreen(
                // Through the gate: an account with profiles asks "¿Quién está viendo?".
                onDone = { nav.navigate(Routes.GATE) { popUpTo(nav.graph.id) { inclusive = true } } }
            )
        }

        composable(Routes.HOME) {
            HomeScreen(
                onChannel = { id, name -> nav.navigate(Routes.channel(id, name)) },
                onTopics = { id, name -> nav.navigate(Routes.topics(id, name)) },
                onReconfigure = { nav.navigate(Routes.SETUP) },
                onLibraryItem = { nav.navigate(Routes.libraryItem(it)) },
                onLibraryCollection = { nav.navigate(Routes.libraryCollection(it)) },
                onIdentify = identify,
                onPlayInternal = play,
                onOpenCastPanel = openCast,
                onSwitchProfile = { nav.navigate(Routes.profiles(cancel = true)) }
            )
        }

        composable(Routes.CAST) {
            CastPanelScreen(onBack = { nav.popBackStack() })
        }

        composable(
            Routes.TOPICS,
            arguments = listOf(
                navArgument("channelId") { type = NavType.LongType },
                navArgument("name") { type = NavType.StringType; defaultValue = "" }
            )
        ) { entry ->
            val id = entry.arguments?.getLong("channelId") ?: 0L
            val name = entry.arguments?.getString("name").orEmpty()
            TopicsScreen(
                channelId = id,
                channelName = name,
                onTopic = { nav.navigate(Routes.channel(id, name, it)) },
                onWholeGroup = { nav.navigate(Routes.channel(id, name)) }
            )
        }

        composable(
            Routes.CHANNEL,
            arguments = listOf(
                navArgument("channelId") { type = NavType.LongType },
                navArgument("name") { type = NavType.StringType; defaultValue = "" },
                navArgument("topicId") { type = NavType.IntType; defaultValue = 0 },
                navArgument("topic") { type = NavType.StringType; defaultValue = "" },
                navArgument("color") { type = NavType.StringType; defaultValue = "" }
            )
        ) { entry ->
            val args = entry.arguments
            val topicId = args?.getInt("topicId") ?: 0
            ChannelScreen(
                channelId = args?.getLong("channelId") ?: 0L,
                channelName = args?.getString("name").orEmpty(),
                onPlayInternal = play,
                onOpenCastPanel = openCast,
                onBack = { nav.popBackStack() },
                topic = if (topicId <= 0) null else ChatTopicDto(
                    id = topicId,
                    title = args?.getString("topic").orEmpty(),
                    color = args?.getString("color")?.takeIf { it.isNotBlank() }
                )
            )
        }

        composable(
            Routes.LIBRARY_ITEM,
            arguments = listOf(navArgument("id") { type = NavType.StringType })
        ) { entry ->
            LibraryItemScreen(
                itemId = entry.arguments?.getString("id").orEmpty(),
                onIdentify = identify,
                onPlayInternal = play,
                onOpenCastPanel = openCast,
                onBack = { nav.popBackStack() },
                onOpenItem = { nav.navigate(Routes.libraryItem(it)) },
                onPerson = { nav.navigate(Routes.libraryPerson(it)) },
                onCollection = { nav.navigate(Routes.libraryCollection(it)) },
                onTrailer = { key, title -> nav.navigate(Routes.trailer(key, title)) }
            )
        }

        composable(
            Routes.TRAILER,
            arguments = listOf(
                navArgument("key") { type = NavType.StringType },
                navArgument("title") { type = NavType.StringType; defaultValue = "" }
            )
        ) { entry ->
            TrailerScreen(
                videoKey = entry.arguments?.getString("key").orEmpty(),
                title = entry.arguments?.getString("title").orEmpty(),
                onBack = { nav.popBackStack() }
            )
        }

        composable(
            Routes.LIBRARY_PERSON,
            arguments = listOf(navArgument("id") { type = NavType.StringType })
        ) { entry ->
            LibraryPersonScreen(
                personId = entry.arguments?.getString("id").orEmpty(),
                onOpenItem = { nav.navigate(Routes.libraryItem(it)) }
            )
        }

        composable(
            Routes.LIBRARY_COLLECTION,
            arguments = listOf(navArgument("id") { type = NavType.StringType })
        ) { entry ->
            LibraryCollectionScreen(
                collectionId = entry.arguments?.getString("id").orEmpty(),
                onOpenItem = { nav.navigate(Routes.libraryItem(it)) }
            )
        }

        composable(
            Routes.LIBRARY_IDENTIFY,
            arguments = listOf(
                navArgument("channelId") { type = NavType.LongType; defaultValue = 0L },
                navArgument("fileId") { type = NavType.StringType; defaultValue = "" },
                navArgument("itemId") { type = NavType.StringType; defaultValue = "" },
                navArgument("kind") { type = NavType.StringType; defaultValue = LibraryKind.MOVIE },
                navArgument("q") { type = NavType.StringType; defaultValue = "" },
                navArgument("season") { type = NavType.IntType; defaultValue = -1 },
                navArgument("episode") { type = NavType.IntType; defaultValue = -1 }
            )
        ) { entry ->
            val args = entry.arguments
            val target = IdentifyTarget(
                channelId = args?.getLong("channelId")?.takeIf { it != 0L },
                fileId = args?.getString("fileId")?.takeIf { it.isNotBlank() },
                itemId = args?.getString("itemId")?.takeIf { it.isNotBlank() },
                kind = args?.getString("kind") ?: LibraryKind.MOVIE,
                query = args?.getString("q").orEmpty(),
                season = args?.getInt("season")?.takeIf { it >= 0 },
                episode = args?.getInt("episode")?.takeIf { it >= 0 }
            )
            IdentifyScreen(target = target, onDone = { nav.popBackStack() })
        }

        composable(
            Routes.PLAYER,
            arguments = listOf(
                navArgument("url") { type = NavType.StringType },
                navArgument("title") { type = NavType.StringType; defaultValue = "" },
                navArgument("channelId") { type = NavType.LongType; defaultValue = 0L },
                navArgument("fileId") { type = NavType.StringType; defaultValue = "" },
                navArgument("startMs") { type = NavType.LongType; defaultValue = 0L }
            )
        ) { entry ->
            PlayerScreen(
                url = entry.arguments?.getString("url").orEmpty(),
                title = entry.arguments?.getString("title").orEmpty(),
                channelId = entry.arguments?.getLong("channelId") ?: 0L,
                fileId = entry.arguments?.getString("fileId").orEmpty(),
                startMs = entry.arguments?.getLong("startMs") ?: 0L,
                onBack = { nav.popBackStack() }
            )
        }
    }
}
