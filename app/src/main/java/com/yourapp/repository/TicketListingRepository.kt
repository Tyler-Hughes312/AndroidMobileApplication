package com.yourapp.repository

// -------- AI usage (prompts) --------
// Prompt: "Implement Firebase-Primary Data Migration Plan" for ticket listings:
//         standardize on Firestore-first access with Room as local cache.

import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import android.util.Log
import com.yourapp.FirestoreCollections
import com.yourapp.FirestoreFields
import com.yourapp.dao.TicketListingDao
import com.yourapp.model.PaymentStatuses
import com.yourapp.model.PayoutStatuses
import com.yourapp.model.TicketListing
import com.yourapp.model.TicketTypes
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
                firestore.collection(FirestoreCollections.TICKET_LISTINGS)
                    .whereEqualTo(FirestoreFields.LOCAL_ID, id)
                    .limit(1)
                    .get(Source.SERVER)
            ).documents.firstOrNull()
        }.getOrNull()
        val remote = listingDocument?.let { mapListingDoc(it) }
        if (remote != null) {
            cacheLocallySafely(remote)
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
                firestore.collection(FirestoreCollections.TICKET_LISTINGS)
                    .whereEqualTo(FirestoreFields.SELLER_ID, sellerId)
                    .get(Source.SERVER)
            ).documents
        }.getOrDefault(emptyList())
        val mapped = sellerListingDocuments.mapNotNull { mapListingDoc(it) }.sortedByDescending { it.createdAt }
        mapped.forEach { cacheLocallySafely(it) }
        return mapped
    }

    suspend fun add(ticketListing: TicketListing) {
        val now = System.currentTimeMillis()
        val listingDocumentReference = if (ticketListing.id > 0) {
            firestore.collection(FirestoreCollections.TICKET_LISTINGS).document(ticketListing.id.toString())
        } else {
            firestore.collection(FirestoreCollections.TICKET_LISTINGS).document()
        }
        val resolvedId = ticketListing.id.takeIf { it > 0 } ?: stableLongFromId(listingDocumentReference.id)
        val resolvedListing = ticketListing.copy(id = resolvedId, updatedAt = now)
        Tasks.await(
            listingDocumentReference.set(
                mapOf(
                    FirestoreFields.LOCAL_ID to resolvedListing.id,
                    FirestoreFields.SELLER_ID to resolvedListing.sellerId,
                    FirestoreFields.EVENT_ID to resolvedListing.eventId,
                    FirestoreFields.EVENT_NAME to resolvedListing.eventName,
                    FirestoreFields.VENUE to resolvedListing.venue,
                    FirestoreFields.EVENT_DATE to resolvedListing.eventDate,
                    FirestoreFields.PRICE to resolvedListing.price,
                    FirestoreFields.QUANTITY_AVAILABLE to resolvedListing.qtyAvailable,
                    FirestoreFields.CREATED_AT to resolvedListing.createdAt,
                    FirestoreFields.UPDATED_AT to resolvedListing.updatedAt,
                    FirestoreFields.TICKET_TYPE to resolvedListing.ticketType,
                    FirestoreFields.VERIFICATION_STATUS to resolvedListing.verificationStatus,
                    FirestoreFields.VERIFICATION_PROOF_URL to resolvedListing.verificationProofUrl,
                    FirestoreFields.VERIFICATION_NOTES to resolvedListing.verificationNotes,
                    FirestoreFields.PAYMENT_STATUS to resolvedListing.paymentStatus,
                    FirestoreFields.PAYOUT_STATUS to resolvedListing.payoutStatus,
                    FirestoreFields.BUYER_USER_ID to resolvedListing.buyerUserId,
                    FirestoreFields.BUYER_CONFIRMED_AT to resolvedListing.buyerConfirmedAt,
                    FirestoreFields.PAYMENT_INTENT_ID to resolvedListing.paymentIntentId,
                    FirestoreFields.CHARGE_ID to resolvedListing.chargeId,
                    FirestoreFields.PAYOUT_REFERENCE to resolvedListing.payoutReference,
                    FirestoreFields.REVIEWED_BY to resolvedListing.reviewedBy,
                    FirestoreFields.REVIEWED_AT to resolvedListing.reviewedAt
                )
            )
        )
        cacheLocallySafely(resolvedListing)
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
                firestore.collection(FirestoreCollections.TICKET_LISTINGS)
                    .whereEqualTo(FirestoreFields.LOCAL_ID, ticketListing.id)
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
            val listingQuerySnapshot = Tasks.await(firestore.collection(FirestoreCollections.TICKET_LISTINGS).get())
            listingQuerySnapshot.documents.forEach { listingDocument ->
                Tasks.await(listingDocument.reference.delete())
            }
        }
        ticketListingDao.deleteAll()
    }

    suspend fun syncFromFirebase(): List<TicketListing> {
        val listingDocuments = runCatching {
            Tasks.await(firestore.collection(FirestoreCollections.TICKET_LISTINGS).get(Source.SERVER)).documents
        }.getOrDefault(emptyList())
        val mapped = listingDocuments.mapNotNull { mapListingDoc(it) }.sortedByDescending { it.createdAt }
        mapped.forEach { cacheLocallySafely(it) }
        return mapped
    }

    private suspend fun cacheLocallySafely(listing: TicketListing) {
        runCatching { ticketListingDao.insert(listing) }
            .onFailure { error ->
                // Remote listing can reference seller IDs not present in local Room users table.
                // Keep UI functional by skipping the cache write instead of crashing the app.
                Log.w(
                    "TicketListingRepository",
                    "Skipping local cache insert for listingId=${listing.id} sellerId=${listing.sellerId}",
                    error
                )
            }
    }

    private fun mapListingDoc(listingDocument: com.google.firebase.firestore.DocumentSnapshot): TicketListing? {
        val sellerId = listingDocument.getString(FirestoreFields.SELLER_ID) ?: return null
        val eventName = listingDocument.getString(FirestoreFields.EVENT_NAME) ?: return null
        val price = listingDocument.getDouble(FirestoreFields.PRICE) ?: 0.0
        val quantityAvailable = (listingDocument.getLong(FirestoreFields.QUANTITY_AVAILABLE) ?: 0L).toInt()
        val createdAt = listingDocument.getLong(FirestoreFields.CREATED_AT) ?: System.currentTimeMillis()
        val localId = listingDocument.getLong(FirestoreFields.LOCAL_ID) ?: stableLongFromId(listingDocument.id)
        return TicketListing(
            id = localId,
            sellerId = sellerId,
            eventId = listingDocument.getLong(FirestoreFields.EVENT_ID),
            eventName = eventName,
            venue = listingDocument.getString(FirestoreFields.VENUE),
            eventDate = listingDocument.getLong(FirestoreFields.EVENT_DATE),
            price = price,
            qtyAvailable = quantityAvailable,
            createdAt = createdAt,
            updatedAt = listingDocument.getLong(FirestoreFields.UPDATED_AT),
            ticketType = listingDocument.getString(FirestoreFields.TICKET_TYPE) ?: TicketTypes.MOBILE_QR,
            verificationStatus = listingDocument.getString(FirestoreFields.VERIFICATION_STATUS) ?: VerificationStatuses.PENDING_REVIEW,
            verificationProofUrl = listingDocument.getString(FirestoreFields.VERIFICATION_PROOF_URL),
            verificationNotes = listingDocument.getString(FirestoreFields.VERIFICATION_NOTES),
            paymentStatus = listingDocument.getString(FirestoreFields.PAYMENT_STATUS) ?: PaymentStatuses.UNPAID,
            payoutStatus = listingDocument.getString(FirestoreFields.PAYOUT_STATUS) ?: PayoutStatuses.NOT_READY,
            buyerUserId = listingDocument.getString(FirestoreFields.BUYER_USER_ID),
            buyerConfirmedAt = listingDocument.getLong(FirestoreFields.BUYER_CONFIRMED_AT),
            paymentIntentId = listingDocument.getString(FirestoreFields.PAYMENT_INTENT_ID),
            chargeId = listingDocument.getString(FirestoreFields.CHARGE_ID),
            payoutReference = listingDocument.getString(FirestoreFields.PAYOUT_REFERENCE),
            reviewedBy = listingDocument.getString(FirestoreFields.REVIEWED_BY),
            reviewedAt = listingDocument.getLong(FirestoreFields.REVIEWED_AT)
        )
    }

    private fun stableLongFromId(rawId: String): Long {
        return rawId.hashCode().toLong() and 0x7fffffff
    }
}
