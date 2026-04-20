package com.yourapp

import com.yourapp.model.TicketListing
import com.yourapp.model.User
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.UUID

class BarDetailsUiTest {

    @Test
    fun `matching tickets include venue field matches and event name matches`() {
        val listings = listOf(
            TicketListing(
                id = 1,
                sellerId = "seller-1",
                eventId = null,
                eventName = "Friday at The Copper Room",
                venue = "The Copper Room",
                eventDate = null,
                price = 25.0,
                qtyAvailable = 2,
                createdAt = 1L
            ),
            TicketListing(
                id = 2,
                sellerId = "seller-2",
                eventId = null,
                eventName = "Warehouse party",
                venue = "Elsewhere",
                eventDate = null,
                price = 30.0,
                qtyAvailable = 1,
                createdAt = 2L
            ),
            TicketListing(
                id = 3,
                sellerId = "seller-3",
                eventId = null,
                eventName = "Late night copper room takeover",
                venue = null,
                eventDate = null,
                price = 45.0,
                qtyAvailable = 4,
                createdAt = 3L
            )
        )

        val matched = matchingTicketListingsForVenue(listings, "The Copper Room")

        assertEquals(listOf(1L, 3L), matched.map { it.id })
    }

    @Test
    fun `friends going only includes users in friend list`() {
        val alice = User(
            id = UUID.fromString("11111111-1111-1111-1111-111111111111"),
            email = "alice@example.com",
            passwordHash = "hash",
            displayName = "Alice",
            bio = null,
            avatarUrl = null,
            isPrivate = false,
            userType = "standard",
            createdAt = 1L,
            updatedAt = 1L
        )
        val bob = User(
            id = UUID.fromString("22222222-2222-2222-2222-222222222222"),
            email = "bob@example.com",
            passwordHash = "hash",
            displayName = "Bob",
            bio = null,
            avatarUrl = null,
            isPrivate = false,
            userType = "standard",
            createdAt = 1L,
            updatedAt = 1L
        )

        val names = friendNamesGoingToVenue(
            goingUserIds = listOf(
                "11111111-1111-1111-1111-111111111111",
                "33333333-3333-3333-3333-333333333333"
            ),
            friends = listOf(alice, bob)
        )

        assertEquals(listOf("Alice"), names)
    }
}
