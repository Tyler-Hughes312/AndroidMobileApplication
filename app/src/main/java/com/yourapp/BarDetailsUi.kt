package com.yourapp

import com.yourapp.model.TicketListing
import com.yourapp.model.User

fun matchingTicketListingsForVenue(
    listings: List<TicketListing>,
    venueName: String
): List<TicketListing> {
    val normalizedVenue = venueName.trim().lowercase()
    if (normalizedVenue.isBlank()) return emptyList()
    val normalizedVenueWithoutArticle = normalizedVenue.removePrefix("the ").trim()
    return listings.filter { listing ->
        val listingVenue = listing.venue?.trim()?.lowercase().orEmpty()
        val eventName = listing.eventName.trim().lowercase()
        listingVenue == normalizedVenue ||
            listingVenue == normalizedVenueWithoutArticle ||
            eventName.contains(normalizedVenue) ||
            (normalizedVenueWithoutArticle.isNotBlank() && eventName.contains(normalizedVenueWithoutArticle))
    }
}

fun friendNamesGoingToVenue(
    goingUserIds: List<String>,
    friends: List<User>
): List<String> {
    if (goingUserIds.isEmpty() || friends.isEmpty()) return emptyList()
    val friendById = friends.associateBy { it.id.toString() }
    return goingUserIds.mapNotNull { userId ->
        val friend = friendById[userId] ?: return@mapNotNull null
        friend.displayName ?: friend.email.substringBefore("@")
    }.distinct()
}
