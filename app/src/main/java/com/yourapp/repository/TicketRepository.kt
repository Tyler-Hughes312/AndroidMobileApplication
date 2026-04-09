package com.yourapp.repository

// -------- AI usage (prompts) --------
// Prompt: "Implement Firebase-Primary Data Migration Plan" for tickets:
//         migrate ticket reads/writes to Firestore-primary with Room cache sync.

import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.yourapp.dao.TicketDao
import com.yourapp.model.Ticket

class TicketRepository(private val ticketDao: TicketDao) {
    private val firestore by lazy { FirebaseFirestore.getInstance() }

    suspend fun getById(id: Long): Ticket? {
        val doc = runCatching {
            Tasks.await(
                firestore.collection("tickets")
                    .whereEqualTo("localId", id)
                    .limit(1)
                    .get(Source.SERVER)
            ).documents.firstOrNull()
        }.getOrNull()
        val remote = doc?.let { mapTicketDoc(it) }
        if (remote != null) {
            ticketDao.insert(remote)
            return remote
        }
        return ticketDao.getById(id)
    }

    suspend fun getAll(): List<Ticket> {
        val remote = syncFromFirebase()
        return if (remote.isNotEmpty()) remote else ticketDao.getAll()
    }

    suspend fun getByUserId(userId: String): List<Ticket> {
        val docs = runCatching {
            Tasks.await(
                firestore.collection("tickets")
                    .whereEqualTo("userId", userId)
                    .get(Source.SERVER)
            ).documents
        }.getOrDefault(emptyList())
        val mapped = docs.mapNotNull { mapTicketDoc(it) }.sortedByDescending { it.createdAt }
        mapped.forEach { ticketDao.insert(it) }
        return if (mapped.isNotEmpty()) mapped else ticketDao.getByUserId(userId)
    }

    suspend fun add(ticket: Ticket) {
        val now = System.currentTimeMillis()
        val docRef = if (ticket.id > 0) {
            firestore.collection("tickets").document(ticket.id.toString())
        } else {
            firestore.collection("tickets").document()
        }
        val resolvedId = ticket.id.takeIf { it > 0 } ?: stableLongFromId(docRef.id)
        val resolvedTicket = ticket.copy(id = resolvedId)
        runCatching {
            Tasks.await(
                docRef.set(
                    mapOf(
                        "localId" to resolvedTicket.id,
                        "userId" to resolvedTicket.userId,
                        "eventId" to resolvedTicket.eventId,
                        "eventName" to resolvedTicket.eventName,
                        "venue" to resolvedTicket.venue,
                        "eventDate" to resolvedTicket.eventDate,
                        "qty" to resolvedTicket.qty,
                        "transactionId" to resolvedTicket.transactionId,
                        "createdAt" to resolvedTicket.createdAt,
                        "updatedAt" to now
                    )
                )
            )
        }
        ticketDao.insert(resolvedTicket)
    }

    suspend fun update(ticket: Ticket) {
        add(ticket)
    }

    suspend fun delete(ticket: Ticket) {
        runCatching {
            val docs = Tasks.await(
                firestore.collection("tickets")
                    .whereEqualTo("localId", ticket.id)
                    .get()
            )
            docs.documents.forEach { doc -> Tasks.await(doc.reference.delete()) }
        }
        ticketDao.delete(ticket)
    }

    suspend fun deleteAll() {
        runCatching {
            val docs = Tasks.await(firestore.collection("tickets").get())
            docs.documents.forEach { doc -> Tasks.await(doc.reference.delete()) }
        }
        ticketDao.deleteAll()
    }

    suspend fun syncFromFirebase(): List<Ticket> {
        val docs = runCatching {
            Tasks.await(firestore.collection("tickets").get(Source.SERVER)).documents
        }.getOrDefault(emptyList())
        val mapped = docs.mapNotNull { mapTicketDoc(it) }.sortedByDescending { it.createdAt }
        mapped.forEach { ticketDao.insert(it) }
        return mapped
    }

    private fun mapTicketDoc(doc: com.google.firebase.firestore.DocumentSnapshot): Ticket? {
        val userId = doc.getString("userId") ?: return null
        val eventId = doc.getLong("eventId") ?: return null
        val qty = (doc.getLong("qty") ?: 1L).toInt()
        val createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis()
        val localId = doc.getLong("localId") ?: stableLongFromId(doc.id)
        return Ticket(
            id = localId,
            userId = userId,
            eventId = eventId,
            eventName = doc.getString("eventName"),
            venue = doc.getString("venue"),
            eventDate = doc.getLong("eventDate"),
            qty = qty,
            transactionId = doc.getLong("transactionId"),
            createdAt = createdAt
        )
    }

    private fun stableLongFromId(rawId: String): Long {
        return rawId.hashCode().toLong() and 0x7fffffff
    }
}
