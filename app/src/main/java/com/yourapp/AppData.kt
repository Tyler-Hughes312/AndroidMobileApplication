package com.yourapp

import androidx.compose.runtime.compositionLocalOf
import com.yourapp.model.User
import com.yourapp.model.Venue

/**
 * App-level data loaded from the database, provided via composition local
 * so any screen can read it with `LocalAppData.current`.
 *
 * Usage in any composable under MainActivity:
 *   val appData = LocalAppData.current
 *   val user = appData.currentUser
 *   val venues = appData.venues
 *   val friends = appData.friends
 */
data class AppData(
    val currentUser: User?,
    val venues: List<Venue>,
    val friends: List<User>
) {
    companion object {
        val empty = AppData(currentUser = null, venues = emptyList(), friends = emptyList())
    }
}

val LocalAppData = compositionLocalOf { AppData.empty }
