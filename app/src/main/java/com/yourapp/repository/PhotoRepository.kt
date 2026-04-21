package com.yourapp.repository

import android.util.Log
import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import com.yourapp.dao.PhotoDao
import com.yourapp.model.Photo

class PhotoRepository(private val photoDao: PhotoDao) {
    companion object {
        private const val TAG = "PhotoRepository"
    }

    private val firestore by lazy { FirebaseFirestore.getInstance() }

    suspend fun getById(id: Long): Photo? = photoDao.getById(id)
    suspend fun getAll(): List<Photo> {
        val remote = syncFromFirebase()
        return if (remote.isNotEmpty()) remote else photoDao.getAll()
    }

    suspend fun getByUserId(userId: String): List<Photo> {
        val identities = resolveUserIdentityCandidates(userId)
        val docsByLegacyField = identities.flatMap { identity ->
            runCatching {
                Tasks.await(
                    firestore.collection("photos")
                        .whereEqualTo("userId", identity)
                        .get(Source.SERVER)
                ).documents
            }.getOrDefault(emptyList())
        }
        val docsByOwnerIds = identities.flatMap { identity ->
            runCatching {
                Tasks.await(
                    firestore.collection("photos")
                        .whereArrayContains("ownerIdentityIds", identity)
                        .get(Source.SERVER)
                ).documents
            }.getOrDefault(emptyList())
        }
        val docs = (docsByLegacyField + docsByOwnerIds).distinctBy { it.id }
        val mapped = docs.mapNotNull { mapPhotoDoc(it) }
        mapped.forEach { safeInsert(it) }
        return if (mapped.isNotEmpty()) mapped else photoDao.getByUserId(userId)
    }

    suspend fun getByProfilePostId(profilePostId: Long): List<Photo> {
        val docs = runCatching {
            Tasks.await(
                firestore.collection("photos")
                    .whereEqualTo("profilePostId", profilePostId)
                    .get(Source.SERVER)
            ).documents
        }.getOrDefault(emptyList())
        val mapped = docs.mapNotNull { mapPhotoDoc(it) }
        mapped.forEach { safeInsert(it) }
        return if (mapped.isNotEmpty()) mapped else photoDao.getByProfilePostId(profilePostId)
    }

    suspend fun add(photo: Photo) {
        val docRef = if (photo.id > 0L) {
            firestore.collection("photos").document(photo.id.toString())
        } else {
            firestore.collection("photos").document()
        }
        val resolvedId = photo.id.takeIf { it > 0L } ?: stableLongFromId(docRef.id)
        val resolvedPhoto = photo.copy(id = resolvedId)
        val identityCandidates = resolveUserIdentityCandidates(resolvedPhoto.userId).toList()
        val authUid = FirebaseAuth.getInstance().currentUser?.uid
        Log.e(
            TAG,
            "Photo write context authUid=$authUid userId=${resolvedPhoto.userId} containsAuth=${authUid != null && identityCandidates.contains(authUid)} identities=$identityCandidates"
        )
        runCatching {
            Tasks.await(
                docRef.set(
                    mapOf(
                        "localId" to resolvedPhoto.id,
                        "userId" to resolvedPhoto.userId,
                        "ownerIdentityIds" to identityCandidates,
                        "url" to resolvedPhoto.url,
                        "thumbnailUrl" to resolvedPhoto.thumbnailUrl,
                        "profilePostId" to resolvedPhoto.profilePostId,
                        "venueId" to resolvedPhoto.venueId,
                        "createdAt" to resolvedPhoto.createdAt
                    )
                )
            )
        }.onFailure { error ->
            val details = when (error) {
                is FirebaseFirestoreException -> "code=${error.code} message=${error.message}"
                else -> "${error::class.java.simpleName}: ${error.message}"
            }
            Log.e(TAG, "Photo metadata write failure -> $details")
            Log.e(
                TAG,
                "Firestore write failed for photo metadata; keeping local copy. userId=${resolvedPhoto.userId}",
                error
            )
        }
        safeInsert(resolvedPhoto)
    }

    suspend fun update(photo: Photo) { photoDao.update(photo) }
    suspend fun delete(photo: Photo) {
        runCatching {
            val docs = Tasks.await(
                firestore.collection("photos")
                    .whereEqualTo("localId", photo.id)
                    .get()
            )
            docs.documents.forEach { doc ->
                Tasks.await(doc.reference.delete())
            }
        }
        photoDao.delete(photo)
    }

    private suspend fun syncFromFirebase(): List<Photo> {
        val docs = runCatching {
            Tasks.await(firestore.collection("photos").get(Source.SERVER)).documents
        }.getOrDefault(emptyList())
        val mapped = docs.mapNotNull { mapPhotoDoc(it) }
        mapped.forEach { safeInsert(it) }
        return mapped
    }

    private fun mapPhotoDoc(doc: com.google.firebase.firestore.DocumentSnapshot): Photo? {
        val userId = doc.getString("userId") ?: return null
        val url = doc.getString("url") ?: return null
        val createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis()
        val localId = doc.getLong("localId") ?: stableLongFromId(doc.id)
        return Photo(
            id = localId,
            userId = userId,
            url = url,
            thumbnailUrl = doc.getString("thumbnailUrl"),
            profilePostId = doc.getLong("profilePostId"),
            venueId = doc.getString("venueId"),
            createdAt = createdAt
        )
    }

    private suspend fun safeInsert(photo: Photo) {
        // Local cache constraints should never crash user flows.
        runCatching { photoDao.insert(photo) }
    }

    private suspend fun resolveUserIdentityCandidates(userId: String): Set<String> {
        val ids = linkedSetOf(userId)
        FirebaseAuth.getInstance().currentUser?.uid?.let { ids += it }
        val directDoc = runCatching {
            Tasks.await(firestore.collection("users").document(userId).get(Source.SERVER))
        }.getOrNull()
        if (directDoc?.exists() == true) {
            ids += directDoc.id
            directDoc.getString("localUserId")?.let { ids += it }
        }
        val byLocal = runCatching {
            Tasks.await(
                firestore.collection("users")
                    .whereEqualTo("localUserId", userId)
                    .limit(1)
                    .get(Source.SERVER)
            ).documents.firstOrNull()
        }.getOrNull()
        if (byLocal != null) {
            ids += byLocal.id
            byLocal.getString("localUserId")?.let { ids += it }
        }
        return ids
    }

    private fun stableLongFromId(rawId: String): Long {
        return rawId.hashCode().toLong() and 0x7fffffff
    }
}
