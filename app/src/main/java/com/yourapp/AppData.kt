package com.yourapp

import androidx.compose.runtime.compositionLocalOf
import com.yourapp.model.Ticket
import com.yourapp.model.TicketListing
import com.yourapp.model.User
import com.yourapp.model.Venue

/**
 * App-level data loaded from the database, provided via composition local
 * so any screen can read it with `LocalAppData.current`.
 */
data class AppData(
    val currentUser: User?,
    val venues: List<Venue>,
    val friends: List<User>,
    val ticketListings: List<TicketListing>,
    val myTickets: List<Ticket>
) {
    companion object {
        val empty = AppData(
            currentUser = null,
            venues = emptyList(),
            friends = emptyList(),
            ticketListings = emptyList(),
            myTickets = emptyList()
        )
    }
}

val LocalAppData = compositionLocalOf { AppData.empty }
