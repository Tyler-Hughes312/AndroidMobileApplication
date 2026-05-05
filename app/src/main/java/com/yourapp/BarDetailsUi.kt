package com.yourapp

import com.yourapp.model.TicketListing
import com.yourapp.model.User
import com.yourapp.model.Venue
import com.yourapp.repository.ProfilePostWithCover

fun matchingTaggedPostsForVenue(
    posts: List<com.yourapp.repository.ProfilePostWithCover>,
    venueId: String,
    venueName: String
): List<com.yourapp.repository.ProfilePostWithCover> {
    val normalizedVenueId = venueId.trim()
    val normalizedVenueName = venueName.trim().lowercase()
    return posts.filter { postWithCover ->
        val taggedVenueId = postWithCover.post.taggedVenueId?.trim().orEmpty()
        val taggedVenueName = postWithCover.post.taggedVenueName?.trim()?.lowercase().orEmpty()
        (normalizedVenueId.isNotBlank() && taggedVenueId == normalizedVenueId) ||
            (normalizedVenueName.isNotBlank() && taggedVenueName == normalizedVenueName)
    }
}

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

fun taggedPostCoverByVenueId(
    posts: List<ProfilePostWithCover>,
    venues: List<Venue>
): Map<String, String?> {
    return venues.associate { venue ->
        val coverUrl = matchingTaggedPostsForVenue(
            posts = posts,
            venueId = venue.id,
            venueName = venue.name
        )
            .firstNotNullOfOrNull { postWithCover ->
                postWithCover.coverPhotoUrl?.takeIf { it.isNotBlank() }
            }
        venue.id to coverUrl
    }
}
