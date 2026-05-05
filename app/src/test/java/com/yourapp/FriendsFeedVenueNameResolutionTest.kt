package com.yourapp

import org.junit.Assert.assertEquals
import org.junit.Test

class FriendsFeedVenueNameResolutionTest {

    @Test
    fun resolveFriendCheckinVenueName_prefersAppVenueName() {
        val name = resolveFriendCheckinVenueName(
            appVenueName = "The Copper Room",
            repositoryVenueName = "Repo Venue",
            checkinVenueName = "Stored Checkin Venue"
        )

        assertEquals("The Copper Room", name)
    }

    @Test
    fun resolveFriendCheckinVenueName_usesStoredCheckinNameWhenVenueMissing() {
        val name = resolveFriendCheckinVenueName(
            appVenueName = null,
            repositoryVenueName = "",
            checkinVenueName = "Neon Alley"
        )

        assertEquals("Neon Alley", name)
    }

    @Test
    fun resolveFriendCheckinVenueName_returnsEmptyWhenNoNamesExist() {
        val name = resolveFriendCheckinVenueName(
            appVenueName = null,
            repositoryVenueName = null,
            checkinVenueName = null
        )

        assertEquals("", name)
    }
}
