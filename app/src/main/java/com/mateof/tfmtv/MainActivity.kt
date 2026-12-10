package com.mateof.tfmtv

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mateof.tfmtv.cast.CastPanelRequests
import com.mateof.tfmtv.ui.TfmTvNavHost
import com.mateof.tfmtv.data.prefs.ServerPreferences
import com.mateof.tfmtv.ui.theme.TfmTvTheme
import com.mateof.tfmtv.ui.theme.appBackground
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var prefs: ServerPreferences
    @Inject lateinit var session: com.mateof.tfmtv.data.repo.UserSession

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        hideSystemBars()
        if (savedInstanceState == null) handle(intent)
        setContent {
            val accent by prefs.accent.collectAsStateWithLifecycle()
            val effects by prefs.effects.collectAsStateWithLifecycle()
            val user by session.user.collectAsStateWithLifecycle()
            TfmTvTheme(accent, effects) {
                androidx.compose.runtime.CompositionLocalProvider(com.mateof.tfmtv.ui.LocalSessionUser provides user) {
                    TfmTvNavHost(
                        modifier = Modifier
                            .fillMaxSize()
                            .appBackground()
                    )
                }
            }
        }
    }

    /** A dialog or the keyboard can bring the bars back: hide them again on return. */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    /**
     * On a phone or tablet the status and navigation bars stay over the app, which is
     * full screen everywhere (a television has none). A swipe from the edge shows them
     * for a moment.
     */
    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    /** The send notification opens the transmission panel. */
    private fun handle(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_OPEN_CAST, false) == true) CastPanelRequests.request()
    }

    companion object {
        const val EXTRA_OPEN_CAST = "open_cast_panel"
    }
}
