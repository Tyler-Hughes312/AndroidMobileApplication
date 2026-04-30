package com.yourapp.repository

import android.util.Log
import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import com.yourapp.FirestoreCollections
import com.yourapp.FirestoreFields
import com.yourapp.LogMessages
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
        val documentsByLegacyUserField = identities.flatMap { identity ->
            runCatching {
                Tasks.await(
                    firestore.collection(FirestoreCollections.PHOTOS)
                        .whereEqualTo(FirestoreFields.USER_ID, identity)
                        .get(Source.SERVER)
                ).documents
            }.getOrDefault(emptyList())
        }
        val documentsByOwnerIdentityIds = identities.flatMap { identity ->
            runCatching {
                Tasks.await(
                    firestore.collection(FirestoreCollections.PHOTOS)
                        .whereArrayContains(FirestoreFields.OWNER_IDENTITY_IDS, identity)
                        .get(Source.SERVER)
                ).documents
            }.getOrDefault(emptyList())
        }
        val photoDocuments = (documentsByLegacyUserField + documentsByOwnerIdentityIds).distinctBy { it.id }
        val mapped = photoDocuments.mapNotNull { mapPhotoDocument(it) }
        mapped.forEach { safeInsert(it) }
        return if (mapped.isNotEmpty()) mapped else photoDao.getByUserId(userId)
    }

    suspend fun getByProfilePostId(profilePostId: Long): List<Photo> {
        val photoDocuments = runCatching {
            Tasks.await(
                firestore.collection(FirestoreCollections.PHOTOS)
                    .whereEqualTo(FirestoreFields.PROFILE_POST_ID, profilePostId)
                    .get(Source.SERVER)
            ).documents
        }.getOrDefault(emptyList())
        val mapped = photoDocuments.mapNotNull { mapPhotoDocument(it) }
        mapped.forEach { safeInsert(it) }
        return if (mapped.isNotEmpty()) mapped else photoDao.getByProfilePostId(profilePostId)
    }

    suspend fun add(photo: Photo) {
        val photoDocumentReference = if (photo.id > 0L) {
            firestore.collection(FirestoreCollections.PHOTOS).document(photo.id.toString())
        } else {
            firestore.collection(FirestoreCollections.PHOTOS).document()
        }
        val resolvedId = photo.id.takeIf { it > 0L } ?: stableLongFromId(photoDocumentReference.id)
        val resolvedPhoto = photo.copy(id = resolvedId)
        val identityCandidates = resolveUserIdentityCandidates(resolvedPhoto.userId).toList()
        val authenticatedFirebaseUserId = FirebaseAuth.getInstance().currentUser?.uid
        Log.e(
            TAG,
            "Photo write context authenticatedFirebaseUserId=$authenticatedFirebaseUserId userId=${resolvedPhoto.userId} containsAuth=${authenticatedFirebaseUserId != null && identityCandidates.contains(authenticatedFirebaseUserId)} identities=$identityCandidates"
        )
        runCatching {
            Tasks.await(
                photoDocumentReference.set(
                    mapOf(
                        FirestoreFields.LOCAL_ID to resolvedPhoto.id,
                        FirestoreFields.USER_ID to resolvedPhoto.userId,
                        FirestoreFields.OWNER_IDENTITY_IDS to identityCandidates,
                        FirestoreFields.URL to resolvedPhoto.url,
                        FirestoreFields.THUMBNAIL_URL to resolvedPhoto.thumbnailUrl,
                        FirestoreFields.PROFILE_POST_ID to resolvedPhoto.profilePostId,
                        FirestoreFields.VENUE_ID to resolvedPhoto.venueId,
                        FirestoreFields.CREATED_AT to resolvedPhoto.createdAt
                    )
                )
            )
        }.onFailure { error ->
            val details = when (error) {
                is FirebaseFirestoreException -> "code=${error.code} message=${error.message}"
                else -> "${error::class.java.simpleName}: ${error.message}"
            }
            Log.e(TAG, "${LogMessages.PHOTO_METADATA_WRITE_FAILURE} $details")
            Log.e(
                TAG,
                "${LogMessages.PHOTO_METADATA_LOCAL_FALLBACK} userId=${resolvedPhoto.userId}",
                error
            )
        }
        safeInsert(resolvedPhoto)
    }

    suspend fun update(photo: Photo) { photoDao.update(photo) }
    suspend fun delete(photo: Photo) {
        runCatching {
            val matchingPhotoQuerySnapshot = Tasks.await(
                firestore.collection(FirestoreCollections.PHOTOS)
                    .whereEqualTo(FirestoreFields.LOCAL_ID, photo.id)
                    .get()
            )
            matchingPhotoQuerySnapshot.documents.forEach { photoDocument ->
                Tasks.await(photoDocument.reference.delete())
            }
        }
        photoDao.delete(photo)
    }

    private suspend fun syncFromFirebase(): List<Photo> {
        val photoDocuments = runCatching {
            Tasks.await(firestore.collection(FirestoreCollections.PHOTOS).get(Source.SERVER)).documents
        }.getOrDefault(emptyList())
        val mapped = photoDocuments.mapNotNull { mapPhotoDocument(it) }
        mapped.forEach { safeInsert(it) }
        return mapped
    }

    private fun mapPhotoDocument(photoDocument: com.google.firebase.firestore.DocumentSnapshot): Photo? {
        val userId = photoDocument.getString(FirestoreFields.USER_ID) ?: return null
        val url = photoDocument.getString(FirestoreFields.URL) ?: return null
        val createdAt = photoDocument.getLong(FirestoreFields.CREATED_AT) ?: System.currentTimeMillis()
        val localId = photoDocument.getLong(FirestoreFields.LOCAL_ID) ?: stableLongFromId(photoDocument.id)
        return Photo(
            id = localId,
            userId = userId,
            url = url,
            thumbnailUrl = photoDocument.getString(FirestoreFields.THUMBNAIL_URL),
            profilePostId = photoDocument.getLong(FirestoreFields.PROFILE_POST_ID),
            venueId = photoDocument.getString(FirestoreFields.VENUE_ID),
            createdAt = createdAt
        )
    }

    private suspend fun safeInsert(photo: Photo) {
        // Local cache constraints should never crash user flows.
        runCatching { photoDao.insert(photo) }
    }

    private suspend fun resolveUserIdentityCandidates(userId: String): Set<String> {
        val ids = linkedSetOf(userId)
        FirebaseAuth.getInstance().currentUser?.uid?.let { firebaseUserId -> ids += firebaseUserId }
        val directUserDocument = runCatching {
            Tasks.await(firestore.collection(FirestoreCollections.USERS).document(userId).get(Source.SERVER))
        }.getOrNull()
        if (directUserDocument?.exists() == true) {
            ids += directUserDocument.id
            directUserDocument.getString(FirestoreFields.LOCAL_USER_ID)?.let { ids += it }
        }
        val userDocumentByLocalId = runCatching {
            Tasks.await(
                firestore.collection(FirestoreCollections.USERS)
                    .whereEqualTo(FirestoreFields.LOCAL_USER_ID, userId)
                    .limit(1)
                    .get(Source.SERVER)
            ).documents.firstOrNull()
        }.getOrNull()
        if (userDocumentByLocalId != null) {
            ids += userDocumentByLocalId.id
            userDocumentByLocalId.getString(FirestoreFields.LOCAL_USER_ID)?.let { ids += it }
        }
        return ids
    }

    private fun stableLongFromId(rawId: String): Long {
        return rawId.hashCode().toLong() and 0x7fffffff
    }
}
