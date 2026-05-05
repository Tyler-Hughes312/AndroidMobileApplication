package com.yourapp.repository

// -------- AI usage (prompts) --------
// Prompt: "Implement Firebase-Primary Data Migration Plan" for going status:
//         write/read via Firestore first, then upsert/read-through Room cache.

import android.util.Log
import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.yourapp.FirestoreCollections
import com.yourapp.FirestoreFields
import com.yourapp.dao.GoingDao
import com.yourapp.model.Going

class GoingRepository(private val goingDao: GoingDao) {
    private val firestore by lazy { FirebaseFirestore.getInstance() }
    private companion object {
        private const val TAG = "GoingRepository"
    }

    suspend fun getById(id: Long): Going? {
        return syncFromFirebase().firstOrNull { it.id == id } ?: goingDao.getById(id)
    }

    suspend fun getAll(): List<Going> {
        val remote = syncFromFirebase()
        return if (remote.isNotEmpty()) remote else goingDao.getAll()
    }

    suspend fun getByUserId(userId: String): List<Going> {
        val goingDocuments = runCatching {
            Tasks.await(
                firestore.collection(FirestoreCollections.GOING)
                    .whereEqualTo(FirestoreFields.USER_ID, userId)
                    .get(Source.SERVER)
            ).documents
        }.onFailure { readError ->
            Log.e(TAG, "getByUserId Firestore read failed userId=$userId", readError)
        }.getOrDefault(emptyList())
        val mapped = goingDocuments.mapNotNull { mapGoingDoc(it) }
        mapped.forEach { safeInsertToCache(it) }
        return if (mapped.isNotEmpty()) mapped else goingDao.getByUserId(userId)
    }

    suspend fun getByVenueId(venueId: String): List<Going> {
        val goingDocuments = runCatching {
            Tasks.await(
                firestore.collection(FirestoreCollections.GOING)
                    .whereEqualTo(FirestoreFields.VENUE_ID, venueId)
                    .get(Source.SERVER)
            ).documents
        }.onFailure { readError ->
            Log.e(TAG, "getByVenueId Firestore read failed venueId=$venueId", readError)
        }.getOrDefault(emptyList())
        val mapped = goingDocuments.mapNotNull { mapGoingDoc(it) }
        mapped.forEach { safeInsertToCache(it) }
        return if (mapped.isNotEmpty()) mapped else goingDao.getByVenueId(venueId)
    }

    suspend fun getCurrentNightByUserId(userId: String): Going? {
        return currentNightEntries(getByUserId(userId))
            .maxByOrNull { it.createdAt }
    }

    suspend fun getCurrentNightByAnyUserId(userId: String): Going? {
        val candidateIds = resolveUserIdentityCandidates(userId)
        return candidateIds
            .mapNotNull { candidate -> getCurrentNightByUserId(candidate) }
            .maxByOrNull { it.createdAt }
    }

    suspend fun getCurrentNightByVenueId(venueId: String): List<Going> {
        return currentNightEntries(getByVenueId(venueId))
    }

    suspend fun getCurrentNightAll(): List<Going> {
        return currentNightEntries(getAll())
    }

    suspend fun add(going: Going) {
        val docId = "${going.userId}_${going.venueId}"
        runCatching {
            Tasks.await(
                firestore.collection(FirestoreCollections.GOING)
                    .document(docId)
                    .set(
                        mapOf(
                            FirestoreFields.USER_ID to going.userId,
                            FirestoreFields.VENUE_ID to going.venueId,
                            "venueName" to going.venueName,
                            FirestoreFields.CREATED_AT to going.createdAt
                        )
                    )
            )
            Log.d(TAG, "add Firestore write success docId=$docId")
        }.onFailure { writeError ->
            Log.e(TAG, "add Firestore write failed docId=$docId userId=${going.userId} venueId=${going.venueId}", writeError)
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
                firestore.collection(FirestoreCollections.GOING)
                    .document(docId)
                    .delete()
            )
        }
        goingDao.delete(going)
    }

    suspend fun checkIn(
        userId: String,
        venueId: String,
        venueName: String? = null,
        createdAt: Long = System.currentTimeMillis()
    ) {
        val activeTonight = currentNightEntries(getByUserId(userId))
        activeTonight.forEach { existing ->
            if (existing.venueId != venueId) {
                deleteByCompositeId(existing.userId, existing.venueId)
            }
        }
        add(
            Going(
                userId = userId,
                venueId = venueId,
                venueName = venueName?.trim()?.takeIf { it.isNotEmpty() },
                createdAt = createdAt
            )
        )
    }

    suspend fun checkOut(userId: String, venueId: String) {
        val activeTonight = currentNightEntries(getByUserId(userId))
        activeTonight
            .filter { it.venueId == venueId }
            .forEach { existing -> deleteByCompositeId(existing.userId, existing.venueId) }
    }

    suspend fun syncFromFirebase(): List<Going> {
        val goingDocuments = runCatching {
            Tasks.await(firestore.collection(FirestoreCollections.GOING).get(Source.SERVER)).documents
        }.onFailure { readError ->
            Log.e(TAG, "syncFromFirebase Firestore read failed", readError)
        }.getOrDefault(emptyList())
        val mapped = goingDocuments.mapNotNull { mapGoingDoc(it) }
        mapped.forEach { safeInsertToCache(it) }
        return mapped
    }

    private fun mapGoingDoc(goingDocument: com.google.firebase.firestore.DocumentSnapshot): Going? {
        val userId = goingDocument.getString(FirestoreFields.USER_ID) ?: return null
        val venueId = goingDocument.getString(FirestoreFields.VENUE_ID) ?: return null
        val createdAt = goingDocument.getLong(FirestoreFields.CREATED_AT) ?: System.currentTimeMillis()
        return Going(
            id = stableLongFromId(goingDocument.id),
            userId = userId,
            venueId = venueId,
            venueName = goingDocument.getString("venueName"),
            createdAt = createdAt
        )
    }

    private fun stableLongFromId(rawId: String): Long {
        return rawId.hashCode().toLong() and 0x7fffffff
    }

    private fun nightWindowStartMs(nowMs: Long = System.currentTimeMillis()): Long {
        val cal = java.util.Calendar.getInstance()
        cal.timeInMillis = nowMs
        val beforeReset = cal.get(java.util.Calendar.HOUR_OF_DAY) < 6
        if (beforeReset) {
            cal.add(java.util.Calendar.DAY_OF_YEAR, -1)
        }
        cal.set(java.util.Calendar.HOUR_OF_DAY, 6)
        cal.set(java.util.Calendar.MINUTE, 0)
        cal.set(java.util.Calendar.SECOND, 0)
        cal.set(java.util.Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    private fun currentNightEntries(items: List<Going>, nowMs: Long = System.currentTimeMillis()): List<Going> {
        val start = nightWindowStartMs(nowMs)
        return items.filter { it.createdAt >= start }
    }

    private suspend fun safeInsertToCache(going: Going) {
        // Firestore may contain ids that are not present in local Room tables yet.
        // Cache write should never crash user-facing flows (like opening Profile).
        runCatching { goingDao.insert(going) }
    }

    private suspend fun deleteByCompositeId(userId: String, venueId: String) {
        val docId = "${userId}_${venueId}"
        runCatching {
            Tasks.await(
                firestore.collection(FirestoreCollections.GOING)
                    .document(docId)
                    .delete()
            )
            Log.d(TAG, "delete Firestore delete success docId=$docId")
        }.onFailure { deleteError ->
            Log.e(TAG, "delete Firestore delete failed docId=$docId", deleteError)
        }
        runCatching {
            goingDao.getByUserId(userId)
                .firstOrNull { it.venueId == venueId }
                ?.let { goingDao.delete(it) }
        }
    }

    private suspend fun resolveUserIdentityCandidates(userId: String): Set<String> {
        val ids = linkedSetOf(userId)
        val directDoc = runCatching {
            Tasks.await(
                firestore.collection(FirestoreCollections.USERS)
                    .document(userId)
                    .get(Source.SERVER)
            )
        }.getOrNull()
        directDoc?.getString(FirestoreFields.LOCAL_USER_ID)?.let { ids += it }

        val byLocal = runCatching {
            Tasks.await(
                firestore.collection(FirestoreCollections.USERS)
                    .whereEqualTo(FirestoreFields.LOCAL_USER_ID, userId)
                    .limit(1)
                    .get(Source.SERVER)
            ).documents.firstOrNull()
        }.getOrNull()
        if (byLocal != null) {
            ids += byLocal.id
            byLocal.getString(FirestoreFields.LOCAL_USER_ID)?.let { ids += it }
        }
        return ids
    }
}
