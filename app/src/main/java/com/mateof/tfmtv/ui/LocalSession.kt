package com.mateof.tfmtv.ui

import androidx.compose.runtime.staticCompositionLocalOf
import com.mateof.tfmtv.data.repo.SessionUser

/** Who uses the app: the screens hide what this user may not do. */
val LocalSessionUser = staticCompositionLocalOf { SessionUser() }
