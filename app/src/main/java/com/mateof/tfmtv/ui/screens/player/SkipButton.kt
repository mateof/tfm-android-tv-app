package com.mateof.tfmtv.ui.screens.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import com.mateof.tfmtv.playback.segments.SkipAction
import com.mateof.tfmtv.ui.components.PillButton

@Composable
fun SkipButton(
    visible: Boolean,
    action: SkipAction?,
    focus: FocusRequester,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier
) {
    var shown by remember { mutableStateOf(SkipAction.INTRO) }
    if (visible && action != null) shown = action
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(260)) + slideInHorizontally(tween(320)) { it / 3 },
        exit = fadeOut(tween(160)),
        modifier = modifier
    ) {
        PillButton(
            label = if (shown == SkipAction.INTRO) "Saltar intro" else "Saltar créditos",
            icon = Icons.Outlined.SkipNext,
            onClick = onSkip,
            modifier = Modifier.focusRequester(focus),
            primary = true
        )
    }
}
