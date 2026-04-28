package com.yourapp

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PostTicketValidationTest {
    @Test
    fun listingReady_requiresMandatoryFields() {
        val result = isPostTicketListingReady(
            eventName = "",
            venue = "Venue",
            price = "75.0",
            qty = "2",
            receiverMethod = "Ticketmaster transfer",
            proofSelected = true,
            squareSellerAccountId = "seller_1"
        )
        assertFalse(result)
    }

    @Test
    fun listingReady_trueWhenFieldsValid() {
        val result = isPostTicketListingReady(
            eventName = "Festival Night",
            venue = "Main Arena",
            price = "120.50",
            qty = "1",
            receiverMethod = "Mobile transfer",
            proofSelected = true,
            squareSellerAccountId = "seller_abc"
        )
        assertTrue(result)
    }
}
