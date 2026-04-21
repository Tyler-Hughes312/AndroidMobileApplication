package com.yourapp.repository

// -------- AI usage (prompts) --------
// Prompt: "Implement Firebase-Primary Data Migration Plan" for going status:
//         write/read via Firestore first, then upsert/read-through Room cache.

import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.yourapp.dao.GoingDao
import com.yourapp.model.Going

class GoingRepository(private val goingDao: GoingDao) {
    private val firestore by lazy { FirebaseFirestore.getInstance() }

    suspend fun getById(id: Long): Going? {
        return syncFromFirebase().firstOrNull { it.id == id } ?: goingDao.getById(id)
    }

    suspend fun getAll(): List<Going> {
        val remote = syncFromFirebase()
        return if (remote.isNotEmpty()) remote else goingDao.getAll()
    }

    suspend fun getByUserId(userId: String): List<Going> {
        val docs = runCatching {
            Tasks.await(
                firestore.collection("going")
                    .whereEqualTo("userId", userId)
                    .get(Source.SERVER)
            ).documents
        }.getOrDefault(emptyList())
        val mapped = docs.mapNotNull { mapGoingDoc(it) }
        mapped.forEach { safeInsertToCache(it) }
        return if (mapped.isNotEmpty()) mapped else goingDao.getByUserId(userId)
    }

    suspend fun getByVenueId(venueId: String): List<Going> {
        val docs = runCatching {
            Tasks.await(
                firestore.collection("going")
                    .whereEqualTo("venueId", venueId)
                    .get(Source.SERVER)
            ).documents
        }.getOrDefault(emptyList())
        val mapped = docs.mapNotNull { mapGoingDoc(it) }
        mapped.forEach { safeInsertToCache(it) }
        return if (mapped.isNotEmpty()) mapped else goingDao.getByVenueId(venueId)
    }

    suspend fun add(going: Going) {
        val docId = "${going.userId}_${going.venueId}"
        runCatching {
            Tasks.await(
                firestore.collection("going")
                    .document(docId)
                    .set(
                        mapOf(
                            "userId" to going.userId,
                            "venueId" to going.venueId,
                            "createdAt" to going.createdAt
                        )
                    )
            )
        }
        safeInsertToCache(going.copy(id = stableLongFromId(docId)))
    }

    suspend fun update(going: Going) {
        add(going)
    }

    suspend fun delete(going: Going) {
        val docId = "${going.userId}_${going.venueId}"
        runCatching {
            Tasks.await(
                firestore.collection("going")
                    .document(docId)
                    .delete()
            )
        }
        goingDao.delete(going)
    }

    suspend fun syncFromFirebase(): List<Going> {
        val docs = runCatching {
            Tasks.await(firestore.collection("going").get(Source.SERVER)).documents
        }.getOrDefault(emptyList())
        val mapped = docs.mapNotNull { mapGoingDoc(it) }
        mapped.forEach { safeInsertToCache(it) }
        return mapped
    }

    private fun mapGoingDoc(doc: com.google.firebase.firestore.DocumentSnapshot): Going? {
        val userId = doc.getString("userId") ?: return null
        val venueId = doc.getString("venueId") ?: return null
        val createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis()
        return Going(
            id = stableLongFromId(doc.id),
            userId = userId,
            venueId = venueId,
            createdAt = createdAt
        )
    }

    private fun stableLongFromId(rawId: String): Long {
        return rawId.hashCode().toLong() and 0x7fffffff
    }

    private suspend fun safeInsertToCache(going: Going) {
        // Firestore may contain ids that are not present in local Room tables yet.
        // Cache write should never crash user-facing flows (like opening Profile).
        runCatching { goingDao.insert(going) }
    }
}
