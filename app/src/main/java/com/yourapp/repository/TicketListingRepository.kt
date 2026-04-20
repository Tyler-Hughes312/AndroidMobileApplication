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
        val doc = runCatching {
            Tasks.await(
                firestore.collection("ticketListings")
                    .whereEqualTo("localId", id)
                    .limit(1)
                    .get(Source.SERVER)
            ).documents.firstOrNull()
        }.getOrNull()
        val remote = doc?.let { mapListingDoc(it) }
        if (remote != null) {
            ticketListingDao.insert(remote)
            return remote
        }
        return ticketListingDao.getById(id)
    }

    suspend fun getAll(): List<TicketListing> {
        val remote = syncFromFirebase()
        return if (remote.isNotEmpty()) remote else ticketListingDao.getAll()
    }

    suspend fun getActiveListings(): List<TicketListing> {
        val remote = syncFromFirebase().filter { it.verificationStatus == VerificationStatuses.ACTIVE }
        return if (remote.isNotEmpty()) remote else ticketListingDao.getByVerificationStatus(VerificationStatuses.ACTIVE)
    }

    suspend fun getByBuyerUserId(buyerUserId: String): List<TicketListing> {
        val remote = syncFromFirebase().filter { it.buyerUserId == buyerUserId }
        return if (remote.isNotEmpty()) remote else ticketListingDao.getByBuyerUserId(buyerUserId)
    }

    suspend fun getBySellerId(sellerId: String): List<TicketListing> {
        val docs = runCatching {
            Tasks.await(
                firestore.collection("ticketListings")
                    .whereEqualTo("sellerId", sellerId)
                    .get(Source.SERVER)
            ).documents
        }.getOrDefault(emptyList())
        val mapped = docs.mapNotNull { mapListingDoc(it) }.sortedByDescending { it.createdAt }
        mapped.forEach { ticketListingDao.insert(it) }
        return if (mapped.isNotEmpty()) mapped else ticketListingDao.getBySellerId(sellerId)
    }

    suspend fun add(ticketListing: TicketListing) {
        val now = System.currentTimeMillis()
        val docRef = if (ticketListing.id > 0) {
            firestore.collection("ticketListings").document(ticketListing.id.toString())
        } else {
            firestore.collection("ticketListings").document()
        }
        val resolvedId = ticketListing.id.takeIf { it > 0 } ?: stableLongFromId(docRef.id)
        val resolvedListing = ticketListing.copy(id = resolvedId, updatedAt = now)
        runCatching {
            Tasks.await(
                docRef.set(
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

    suspend fun markPaidHeld(listingId: Long, buyerUserId: String, paymentIntentId: String, chargeId: String?) {
        val listing = getById(listingId) ?: return
        val now = System.currentTimeMillis()
        update(markPaidHeldTransition(listing, buyerUserId, paymentIntentId, chargeId, now))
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
            val docs = Tasks.await(
                firestore.collection("ticketListings")
                    .whereEqualTo("localId", ticketListing.id)
                    .get()
            )
            docs.documents.forEach { doc -> Tasks.await(doc.reference.delete()) }
        }
        ticketListingDao.delete(ticketListing)
    }

    suspend fun deleteAll() {
        runCatching {
            val docs = Tasks.await(firestore.collection("ticketListings").get())
            docs.documents.forEach { doc -> Tasks.await(doc.reference.delete()) }
        }
        ticketListingDao.deleteAll()
    }

    suspend fun syncFromFirebase(): List<TicketListing> {
        val docs = runCatching {
            Tasks.await(firestore.collection("ticketListings").get(Source.SERVER)).documents
        }.getOrDefault(emptyList())
        val mapped = docs.mapNotNull { mapListingDoc(it) }.sortedByDescending { it.createdAt }
        mapped.forEach { ticketListingDao.insert(it) }
        return mapped
    }

    private fun mapListingDoc(doc: com.google.firebase.firestore.DocumentSnapshot): TicketListing? {
        val sellerId = doc.getString("sellerId") ?: return null
        val eventName = doc.getString("eventName") ?: return null
        val price = doc.getDouble("price") ?: 0.0
        val qtyAvailable = (doc.getLong("qtyAvailable") ?: 0L).toInt()
        val createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis()
        val localId = doc.getLong("localId") ?: stableLongFromId(doc.id)
        return TicketListing(
            id = localId,
            sellerId = sellerId,
            eventId = doc.getLong("eventId"),
            eventName = eventName,
            venue = doc.getString("venue"),
            eventDate = doc.getLong("eventDate"),
            price = price,
            qtyAvailable = qtyAvailable,
            createdAt = createdAt,
            updatedAt = doc.getLong("updatedAt"),
            ticketType = doc.getString("ticketType") ?: "mobile_qr",
            verificationStatus = doc.getString("verificationStatus") ?: VerificationStatuses.PENDING_REVIEW,
            verificationProofUrl = doc.getString("verificationProofUrl"),
            verificationNotes = doc.getString("verificationNotes"),
            paymentStatus = doc.getString("paymentStatus") ?: PaymentStatuses.UNPAID,
            payoutStatus = doc.getString("payoutStatus") ?: PayoutStatuses.NOT_READY,
            buyerUserId = doc.getString("buyerUserId"),
            buyerConfirmedAt = doc.getLong("buyerConfirmedAt"),
            paymentIntentId = doc.getString("paymentIntentId"),
            chargeId = doc.getString("chargeId"),
            payoutReference = doc.getString("payoutReference"),
            reviewedBy = doc.getString("reviewedBy"),
            reviewedAt = doc.getLong("reviewedAt")
        )
    }

    private fun stableLongFromId(rawId: String): Long {
        return rawId.hashCode().toLong() and 0x7fffffff
    }
}
