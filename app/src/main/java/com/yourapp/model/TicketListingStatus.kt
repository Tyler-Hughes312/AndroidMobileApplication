package com.yourapp.model

object TicketTypes {
    const val MOBILE_QR = "mobile_qr"
}

object VerificationStatuses {
    const val PENDING_REVIEW = "pending_review"
    const val ACTIVE = "active"
    const val REJECTED = "rejected"
}

object PaymentStatuses {
    const val UNPAID = "unpaid"
    const val PAID_HELD = "paid_held"
    const val REFUNDED = "refunded"
}

object PayoutStatuses {
    const val NOT_READY = "not_ready"
    const val HELD = "held"
    const val RELEASING = "releasing"
    const val RELEASED = "released"
}
