package com.yourapp.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "ticket_listings",
    foreignKeys = [
        ForeignKey(entity = User::class, parentColumns = ["id"], childColumns = ["sellerId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = Event::class, parentColumns = ["id"], childColumns = ["eventId"], onDelete = ForeignKey.SET_NULL)
    ],
    indices = [Index(value = ["eventId"])]
)
data class TicketListing(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sellerId: String,
    val eventId: Long? = null,
    val eventName: String,
    val venue: String? = null,
    val eventDate: Long? = null,
    val price: Double,
    val qtyAvailable: Int,
    val createdAt: Long,
    val updatedAt: Long? = null,
    val ticketType: String = TicketTypes.MOBILE_QR,
    val verificationStatus: String = VerificationStatuses.PENDING_REVIEW,
    val verificationProofUrl: String? = null,
    val verificationNotes: String? = null,
    val paymentStatus: String = PaymentStatuses.UNPAID,
    val payoutStatus: String = PayoutStatuses.NOT_READY,
    val buyerUserId: String? = null,
    val buyerConfirmedAt: Long? = null,
    val paymentIntentId: String? = null,
    val chargeId: String? = null,
    val payoutReference: String? = null,
    val reviewedBy: String? = null,
    val reviewedAt: Long? = null
)
