package com.yourapp.repository

// -------- AI usage (prompts) --------
// Prompt: "Implement Firebase-Primary Data Migration Plan" for tickets:
//         migrate ticket reads/writes to Firestore-primary with Room cache sync.

import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.yourapp.FirestoreCollections
import com.yourapp.FirestoreFields
import com.yourapp.dao.TicketDao
import com.yourapp.model.Ticket

class TicketRepository(private val ticketDao: TicketDao) {
    private val firestore by lazy { FirebaseFirestore.getInstance() }

    suspend fun getById(id: Long): Ticket? {
        val ticketDocument = runCatching {
            Tasks.await(
                firestore.collection(FirestoreCollections.TICKETS)
                    .whereEqualTo(FirestoreFields.LOCAL_ID, id)
                    .limit(1)
                    .get(Source.SERVER)
            ).documents.firstOrNull()
        }.getOrNull()
        val remote = ticketDocument?.let { mapTicketDocument(it) }
        if (remote != null) {
            ticketDao.insert(remote)
            return remote
        }
        return null
    }

    suspend fun getAll(): List<Ticket> {
        return syncFromFirebase()
    }

    suspend fun getByUserId(userId: String): List<Ticket> {
        val ticketDocuments = runCatching {
            Tasks.await(
                firestore.collection(FirestoreCollections.TICKETS)
                    .whereEqualTo(FirestoreFields.USER_ID, userId)
                    .get(Source.SERVER)
            ).documents
        }.getOrDefault(emptyList())
        val mapped = ticketDocuments.mapNotNull { mapTicketDocument(it) }.sortedByDescending { it.createdAt }
        mapped.forEach { ticketDao.insert(it) }
        return mapped
    }

    suspend fun add(ticket: Ticket) {
        val now = System.currentTimeMillis()
        val ticketDocumentReference = if (ticket.id > 0) {
            firestore.collection(FirestoreCollections.TICKETS).document(ticket.id.toString())
        } else {
            firestore.collection(FirestoreCollections.TICKETS).document()
        }
        val resolvedId = ticket.id.takeIf { it > 0 } ?: stableLongFromId(ticketDocumentReference.id)
        val resolvedTicket = ticket.copy(id = resolvedId)
        runCatching {
            Tasks.await(
                ticketDocumentReference.set(
                    mapOf(
                        FirestoreFields.LOCAL_ID to resolvedTicket.id,
                        FirestoreFields.USER_ID to resolvedTicket.userId,
                        FirestoreFields.EVENT_ID to resolvedTicket.eventId,
                        FirestoreFields.EVENT_NAME to resolvedTicket.eventName,
                        FirestoreFields.VENUE to resolvedTicket.venue,
                        FirestoreFields.EVENT_DATE to resolvedTicket.eventDate,
                        FirestoreFields.QUANTITY to resolvedTicket.qty,
                        FirestoreFields.TRANSACTION_ID to resolvedTicket.transactionId,
                        FirestoreFields.CREATED_AT to resolvedTicket.createdAt,
                        FirestoreFields.UPDATED_AT to now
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
            val matchingTicketQuerySnapshot = Tasks.await(
                firestore.collection(FirestoreCollections.TICKETS)
                    .whereEqualTo(FirestoreFields.LOCAL_ID, ticket.id)
                    .get()
            )
            matchingTicketQuerySnapshot.documents.forEach { ticketDocument ->
                Tasks.await(ticketDocument.reference.delete())
            }
        }
        ticketDao.delete(ticket)
    }

    suspend fun deleteAll() {
        runCatching {
            val ticketQuerySnapshot = Tasks.await(firestore.collection(FirestoreCollections.TICKETS).get())
            ticketQuerySnapshot.documents.forEach { ticketDocument ->
                Tasks.await(ticketDocument.reference.delete())
            }
        }
        ticketDao.deleteAll()
    }

    suspend fun syncFromFirebase(): List<Ticket> {
        val ticketDocuments = runCatching {
            Tasks.await(firestore.collection(FirestoreCollections.TICKETS).get(Source.SERVER)).documents
        }.getOrDefault(emptyList())
        val mapped = ticketDocuments.mapNotNull { mapTicketDocument(it) }.sortedByDescending { it.createdAt }
        mapped.forEach { ticketDao.insert(it) }
        return mapped
    }

    private fun mapTicketDocument(ticketDocument: com.google.firebase.firestore.DocumentSnapshot): Ticket? {
        val userId = ticketDocument.getString(FirestoreFields.USER_ID) ?: return null
        val eventId = ticketDocument.getLong(FirestoreFields.EVENT_ID) ?: return null
        val ticketQuantity = (ticketDocument.getLong(FirestoreFields.QUANTITY) ?: 1L).toInt()
        val createdAt = ticketDocument.getLong(FirestoreFields.CREATED_AT) ?: System.currentTimeMillis()
        val localId = ticketDocument.getLong(FirestoreFields.LOCAL_ID) ?: stableLongFromId(ticketDocument.id)
        return Ticket(
            id = localId,
            userId = userId,
            eventId = eventId,
            eventName = ticketDocument.getString(FirestoreFields.EVENT_NAME),
            venue = ticketDocument.getString(FirestoreFields.VENUE),
            eventDate = ticketDocument.getLong(FirestoreFields.EVENT_DATE),
            qty = ticketQuantity,
            transactionId = ticketDocument.getLong(FirestoreFields.TRANSACTION_ID),
            createdAt = createdAt
        )
    }

    private fun stableLongFromId(rawId: String): Long {
        return rawId.hashCode().toLong() and 0x7fffffff
    }
}
