package com.yourapp.repository

// -------- AI usage (prompts) --------
// Prompt: "Implement Firebase-Primary Data Migration Plan" for ticket listings:
//         standardize on Firestore-first access with Room as local cache.

import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.yourapp.dao.TicketListingDao
import com.yourapp.model.PaymentStatuses
import com.yourapp.model.PayoutStatuses
import com.yourapp.model.TicketListing
import com.yourapp.model.VerificationStatuses
import com.yourapp.model.approveListing as approveListingTransition
import com.yourapp.model.markBuyerConfirmed as markBuyerConfirmedTransition
import com.yourapp.model.markListingPaidHeld as markPaidHeldTransition
import com.yourapp.model.markPayoutReleased as markPayoutReleasedTransition
import com.yourapp.model.rejectListing as rejectListingTransition

class TicketListingRepository(private val ticketListingDao: TicketListingDao) {
    private val firestore by lazy { FirebaseFirestore.getInstance() }

    suspend fun getById(id: Long): TicketListing? {
        val listingDocument = runCatching {
            Tasks.await(
                firestore.collection("ticketListings")
                    .whereEqualTo("localId", id)
                    .limit(1)
                    .get(Source.SERVER)
            ).documents.firstOrNull()
        }.getOrNull()
        val remote = listingDocument?.let { mapListingDoc(it) }
        if (remote != null) {
            ticketListingDao.insert(remote)
            return remote
        }
        return null
    }

    suspend fun getAll(): List<TicketListing> {
        return syncFromFirebase()
    }

    suspend fun getActiveListings(): List<TicketListing> {
        return syncFromFirebase().filter { it.verificationStatus == VerificationStatuses.ACTIVE }
    }

    suspend fun getByBuyerUserId(buyerUserId: String): List<TicketListing> {
        return syncFromFirebase().filter { it.buyerUserId == buyerUserId }
    }

    suspend fun getBySellerId(sellerId: String): List<TicketListing> {
        val sellerListingDocuments = runCatching {
            Tasks.await(
                firestore.collection("ticketListings")
                    .whereEqualTo("sellerId", sellerId)
                    .get(Source.SERVER)
            ).documents
        }.getOrDefault(emptyList())
        val mapped = sellerListingDocuments.mapNotNull { mapListingDoc(it) }.sortedByDescending { it.createdAt }
        mapped.forEach { ticketListingDao.insert(it) }
        return mapped
    }

    suspend fun add(ticketListing: TicketListing) {
        val now = System.currentTimeMillis()
        val listingDocumentReference = if (ticketListing.id > 0) {
            firestore.collection("ticketListings").document(ticketListing.id.toString())
        } else {
            firestore.collection("ticketListings").document()
        }
        val resolvedId = ticketListing.id.takeIf { it > 0 } ?: stableLongFromId(listingDocumentReference.id)
        val resolvedListing = ticketListing.copy(id = resolvedId, updatedAt = now)
        runCatching {
            Tasks.await(
                listingDocumentReference.set(
                    mapOf(
                        "localId" to resolvedListing.id,
                        "sellerId" to resolvedListing.sellerId,
                        "eventId" to resolvedListing.eventId,
                        "eventName" to resolvedListing.eventName,
                        "venue" to resolvedListing.venue,
                        "eventDate" to resolvedListing.eventDate,
                        "price" to resolvedListing.price,
                        "qtyAvailable" to resolvedListing.qtyAvailable,
                        "createdAt" to resolvedListing.createdAt,
                        "updatedAt" to resolvedListing.updatedAt,
                        "ticketType" to resolvedListing.ticketType,
                        "verificationStatus" to resolvedListing.verificationStatus,
                        "verificationProofUrl" to resolvedListing.verificationProofUrl,
                        "verificationNotes" to resolvedListing.verificationNotes,
                        "paymentStatus" to resolvedListing.paymentStatus,
                        "payoutStatus" to resolvedListing.payoutStatus,
                        "buyerUserId" to resolvedListing.buyerUserId,
                        "buyerConfirmedAt" to resolvedListing.buyerConfirmedAt,
                        "paymentIntentId" to resolvedListing.paymentIntentId,
                        "chargeId" to resolvedListing.chargeId,
                        "payoutReference" to resolvedListing.payoutReference,
                        "reviewedBy" to resolvedListing.reviewedBy,
                        "reviewedAt" to resolvedListing.reviewedAt
                    )
                )
            )
        }
        ticketListingDao.insert(resolvedListing)
    }

    suspend fun update(ticketListing: TicketListing) {
        add(ticketListing)
    }

    suspend fun approveListing(listingId: Long, reviewerId: String) {
        val listing = getById(listingId) ?: return
        val now = System.currentTimeMillis()
        update(approveListingTransition(listing, reviewerId, now))
    }

    suspend fun rejectListing(listingId: Long, reviewerId: String, notes: String) {
        val listing = getById(listingId) ?: return
        val now = System.currentTimeMillis()
        update(rejectListingTransition(listing, reviewerId, notes, now))
    }

    suspend fun markPaidHeld(listingId: Long, buyerUserId: String, paymentReferenceId: String, chargeId: String?) {
        val listing = getById(listingId) ?: return
        val now = System.currentTimeMillis()
        update(markPaidHeldTransition(listing, buyerUserId, paymentReferenceId, chargeId, now))
    }

    suspend fun markBuyerConfirmed(listingId: Long) {
        val listing = getById(listingId) ?: return
        val now = System.currentTimeMillis()
        update(markBuyerConfirmedTransition(listing, now))
    }

    suspend fun markPayoutReleased(listingId: Long, payoutReference: String?) {
        val listing = getById(listingId) ?: return
        val now = System.currentTimeMillis()
        update(markPayoutReleasedTransition(listing, payoutReference, now))
    }

    suspend fun delete(ticketListing: TicketListing) {
        runCatching {
            val matchingListingQuerySnapshot = Tasks.await(
                firestore.collection("ticketListings")
                    .whereEqualTo("localId", ticketListing.id)
                    .get()
            )
            matchingListingQuerySnapshot.documents.forEach { listingDocument ->
                Tasks.await(listingDocument.reference.delete())
            }
        }
        ticketListingDao.delete(ticketListing)
    }

    suspend fun deleteAll() {
        runCatching {
            val listingQuerySnapshot = Tasks.await(firestore.collection("ticketListings").get())
            listingQuerySnapshot.documents.forEach { listingDocument ->
                Tasks.await(listingDocument.reference.delete())
            }
        }
        ticketListingDao.deleteAll()
    }

    suspend fun syncFromFirebase(): List<TicketListing> {
        val listingDocuments = runCatching {
            Tasks.await(firestore.collection("ticketListings").get(Source.SERVER)).documents
        }.getOrDefault(emptyList())
        val mapped = listingDocuments.mapNotNull { mapListingDoc(it) }.sortedByDescending { it.createdAt }
        mapped.forEach { ticketListingDao.insert(it) }
        return mapped
    }

    private fun mapListingDoc(listingDocument: com.google.firebase.firestore.DocumentSnapshot): TicketListing? {
        val sellerId = listingDocument.getString("sellerId") ?: return null
        val eventName = listingDocument.getString("eventName") ?: return null
        val price = listingDocument.getDouble("price") ?: 0.0
        val quantityAvailable = (listingDocument.getLong("qtyAvailable") ?: 0L).toInt()
        val createdAt = listingDocument.getLong("createdAt") ?: System.currentTimeMillis()
        val localId = listingDocument.getLong("localId") ?: stableLongFromId(listingDocument.id)
        return TicketListing(
            id = localId,
            sellerId = sellerId,
            eventId = listingDocument.getLong("eventId"),
            eventName = eventName,
            venue = listingDocument.getString("venue"),
            eventDate = listingDocument.getLong("eventDate"),
            price = price,
            qtyAvailable = quantityAvailable,
            createdAt = createdAt,
            updatedAt = listingDocument.getLong("updatedAt"),
            ticketType = listingDocument.getString("ticketType") ?: "mobile_qr",
            verificationStatus = listingDocument.getString("verificationStatus") ?: VerificationStatuses.PENDING_REVIEW,
            verificationProofUrl = listingDocument.getString("verificationProofUrl"),
            verificationNotes = listingDocument.getString("verificationNotes"),
            paymentStatus = listingDocument.getString("paymentStatus") ?: PaymentStatuses.UNPAID,
            payoutStatus = listingDocument.getString("payoutStatus") ?: PayoutStatuses.NOT_READY,
            buyerUserId = listingDocument.getString("buyerUserId"),
            buyerConfirmedAt = listingDocument.getLong("buyerConfirmedAt"),
            paymentIntentId = listingDocument.getString("paymentIntentId"),
            chargeId = listingDocument.getString("chargeId"),
            payoutReference = listingDocument.getString("payoutReference"),
            reviewedBy = listingDocument.getString("reviewedBy"),
            reviewedAt = listingDocument.getLong("reviewedAt")
        )
    }

    private fun stableLongFromId(rawId: String): Long {
        return rawId.hashCode().toLong() and 0x7fffffff
    }
}
