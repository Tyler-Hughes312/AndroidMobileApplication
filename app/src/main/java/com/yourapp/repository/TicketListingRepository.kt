package com.yourapp.repository

// -------- AI usage (prompts) --------
// Prompt: "Implement Firebase-Primary Data Migration Plan" for ticket listings:
//         standardize on Firestore-first access with Room as local cache.

import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.yourapp.dao.TicketListingDao
import com.yourapp.model.TicketListing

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
                        "updatedAt" to resolvedListing.updatedAt
                    )
                )
            )
        }
        ticketListingDao.insert(resolvedListing)
    }

    suspend fun update(ticketListing: TicketListing) {
        add(ticketListing)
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
            updatedAt = doc.getLong("updatedAt")
        )
    }

    private fun stableLongFromId(rawId: String): Long {
        return rawId.hashCode().toLong() and 0x7fffffff
    }
}
