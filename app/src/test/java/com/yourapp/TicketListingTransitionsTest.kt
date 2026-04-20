package com.yourapp

import com.yourapp.model.PaymentStatuses
import com.yourapp.model.PayoutStatuses
import com.yourapp.model.TicketListing
import com.yourapp.model.TicketTypes
import com.yourapp.model.VerificationStatuses
import com.yourapp.model.approveListing
import com.yourapp.model.markBuyerConfirmed
import com.yourapp.model.markListingPaidHeld
import com.yourapp.model.markPayoutReleased
import com.yourapp.model.rejectListing
import org.junit.Assert.assertEquals
import org.junit.Test

class TicketListingTransitionsTest {
    private fun seedListing(): TicketListing {
        return TicketListing(
            id = 1,
            sellerId = "seller-1",
            eventName = "Event",
            venue = "Venue",
            price = 99.0,
            qtyAvailable = 1,
            createdAt = 10L,
            ticketType = TicketTypes.MOBILE_QR,
            verificationStatus = VerificationStatuses.PENDING_REVIEW
        )
    }

    @Test
    fun `approve listing sets active and reviewer fields`() {
        val listing = approveListing(seedListing(), "reviewer-1", now = 50L)
        assertEquals(VerificationStatuses.ACTIVE, listing.verificationStatus)
        assertEquals("reviewer-1", listing.reviewedBy)
        assertEquals(50L, listing.reviewedAt)
    }

    @Test
    fun `reject listing sets rejected and notes`() {
        val listing = rejectListing(seedListing(), "reviewer-1", "bad proof", now = 60L)
        assertEquals(VerificationStatuses.REJECTED, listing.verificationStatus)
        assertEquals("bad proof", listing.verificationNotes)
    }

    @Test
    fun `paid held then release updates payment and payout statuses`() {
        val paid = markListingPaidHeld(seedListing(), "buyer-1", "pi_1", null, now = 70L)
        assertEquals(PaymentStatuses.PAID_HELD, paid.paymentStatus)
        assertEquals(PayoutStatuses.HELD, paid.payoutStatus)
        assertEquals("buyer-1", paid.buyerUserId)

        val confirmed = markBuyerConfirmed(paid, now = 80L)
        assertEquals(PayoutStatuses.RELEASING, confirmed.payoutStatus)
        assertEquals(80L, confirmed.buyerConfirmedAt)

        val released = markPayoutReleased(confirmed, payoutReference = "po_1", now = 90L)
        assertEquals(PayoutStatuses.RELEASED, released.payoutStatus)
        assertEquals("po_1", released.payoutReference)
    }
}
