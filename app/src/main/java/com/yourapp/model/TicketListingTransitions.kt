package com.yourapp.model

fun approveListing(listing: TicketListing, reviewerId: String, now: Long): TicketListing {
    return listing.copy(
        verificationStatus = VerificationStatuses.ACTIVE,
        verificationNotes = null,
        reviewedBy = reviewerId,
        reviewedAt = now,
        updatedAt = now
    )
}

fun rejectListing(listing: TicketListing, reviewerId: String, notes: String, now: Long): TicketListing {
    return listing.copy(
        verificationStatus = VerificationStatuses.REJECTED,
        verificationNotes = notes,
        reviewedBy = reviewerId,
        reviewedAt = now,
        updatedAt = now
    )
}

fun markListingPaidHeld(
    listing: TicketListing,
    buyerUserId: String,
    paymentReferenceId: String,
    chargeId: String?,
    now: Long
): TicketListing {
    return listing.copy(
        paymentStatus = PaymentStatuses.PAID_HELD,
        payoutStatus = PayoutStatuses.HELD,
        buyerUserId = buyerUserId,
        paymentIntentId = paymentReferenceId,
        chargeId = chargeId,
        updatedAt = now
    )
}

fun markBuyerConfirmed(listing: TicketListing, now: Long): TicketListing {
    return listing.copy(
        buyerConfirmedAt = now,
        payoutStatus = PayoutStatuses.RELEASING,
        updatedAt = now
    )
}

fun markPayoutReleased(listing: TicketListing, payoutReference: String?, now: Long): TicketListing {
    return listing.copy(
        payoutStatus = PayoutStatuses.RELEASED,
        payoutReference = payoutReference,
        updatedAt = now
    )
}
