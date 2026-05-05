package com.yourapp.repository

// Prompt: "Agent 2 - add ProfilePostWithCover and getPostsWithCoverByUserId using first photo thumbnail/url."
// Prompt: "Implement Firebase-Primary Data Migration Plan" for profile post metadata:
//         Firestore-primary persistence with Room cache and existing UI contracts preserved.
import android.util.Log
import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.yourapp.FirestoreCollections
import com.yourapp.FirestoreFields
import com.yourapp.LogMessages
import com.yourapp.dao.PhotoDao
import com.yourapp.dao.ProfilePostDao
import com.yourapp.model.ProfilePost

data class ProfilePostWithCover(
    val post: ProfilePost,
    val coverPhotoUrl: String?
)

class ProfilePostRepository(
    private val profilePostDao: ProfilePostDao,
    private val photoDao: PhotoDao
) {
    companion object {
        private const val TAG = "ProfilePostRepository"
    }

    private val firestore by lazy { FirebaseFirestore.getInstance() }
    private val identityCache = mutableMapOf<String, Set<String>>()

    suspend fun getById(id: Long): ProfilePost? {
        val postDocument = runCatching {
            Tasks.await(
                firestore.collection(FirestoreCollections.PROFILE_POSTS)
                    .whereEqualTo(FirestoreFields.LOCAL_ID, id)
                    .limit(1)
                    .get(Source.SERVER)
            ).documents.firstOrNull()
        }.getOrNull()
        val remote = postDocument?.let { mapPostDocument(it) }
        if (remote != null) {
            safeInsert(remote)
            return remote
        }
        return profilePostDao.getById(id)
    }

    suspend fun getAll(): List<ProfilePost> {
        val remote = syncFromFirebase()
        return if (remote.isNotEmpty()) remote else profilePostDao.getAll()
    }

    suspend fun getByUserId(userId: String): List<ProfilePost> {
        val identities = resolveUserIdentityCandidates(userId)
        val documentsByLegacyUserField = identities.flatMap { identity ->
            runCatching {
                Tasks.await(
                    firestore.collection(FirestoreCollections.PROFILE_POSTS)
                        .whereEqualTo(FirestoreFields.USER_ID, identity)
                        .get(Source.SERVER)
                ).documents
            }.getOrDefault(emptyList())
        }
        val documentsByOwnerIdentityIds = identities.flatMap { identity ->
            runCatching {
                Tasks.await(
                    firestore.collection(FirestoreCollections.PROFILE_POSTS)
                        .whereArrayContains(FirestoreFields.OWNER_IDENTITY_IDS, identity)
                        .get(Source.SERVER)
                ).documents
            }.getOrDefault(emptyList())
        }
        val postDocuments = (documentsByLegacyUserField + documentsByOwnerIdentityIds).distinctBy { it.id }
        val mapped = postDocuments.mapNotNull { mapPostDocument(it) }.sortedByDescending { it.createdAt }
        mapped.forEach { safeInsert(it) }
        return if (mapped.isNotEmpty()) mapped else profilePostDao.getByUserId(userId)
    }

    suspend fun getPostsWithCoverByUserId(userId: String): List<ProfilePostWithCover> {
        val posts = getByUserId(userId)
        val remoteCoverByPostId = fetchCoverPhotoUrlsFromRemote(posts.map { it.id })
        return posts.map { post ->
            val coverPhotoUrl = remoteCoverByPostId[post.id]
                ?: photoDao.getByProfilePostId(post.id)
                    .firstOrNull()
                    ?.let { photo -> photo.thumbnailUrl ?: photo.url }
            ProfilePostWithCover(post = post, coverPhotoUrl = coverPhotoUrl)
        }
    }

    suspend fun getAllPostsWithCover(): List<ProfilePostWithCover> {
        val posts = getAll()
        val remoteCoverByPostId = fetchCoverPhotoUrlsFromRemote(posts.map { it.id })
        return posts.map { post ->
            val coverPhotoUrl = remoteCoverByPostId[post.id]
                ?: photoDao.getByProfilePostId(post.id)
                    .firstOrNull()
                    ?.let { photo -> photo.thumbnailUrl ?: photo.url }
            ProfilePostWithCover(post = post, coverPhotoUrl = coverPhotoUrl)
        }
    }

    suspend fun getPostsWithCoverByTaggedVenueId(venueId: String): List<ProfilePostWithCover> {
        val trimmedVenueId = venueId.trim()
        if (trimmedVenueId.isBlank()) return emptyList()
        val taggedVenuePostDocuments = runCatching {
            Tasks.await(
                firestore.collection(FirestoreCollections.PROFILE_POSTS)
                    .whereEqualTo(FirestoreFields.TAGGED_VENUE_ID, trimmedVenueId)
                    .get(Source.SERVER)
            ).documents
        }.getOrDefault(emptyList())
        val mapped = taggedVenuePostDocuments.mapNotNull { mapPostDocument(it) }.sortedByDescending { it.createdAt }
        mapped.forEach { safeInsert(it) }
        val posts = if (mapped.isNotEmpty()) mapped else profilePostDao.getByTaggedVenueId(trimmedVenueId)
        val remoteCoverByPostId = fetchCoverPhotoUrlsFromRemote(posts.map { it.id })
        return posts.map { post ->
            val coverPhotoUrl = remoteCoverByPostId[post.id]
                ?: photoDao.getByProfilePostId(post.id)
                    .firstOrNull()
                    ?.let { photo -> photo.thumbnailUrl ?: photo.url }
            ProfilePostWithCover(post = post, coverPhotoUrl = coverPhotoUrl)
        }
    }

    suspend fun add(profilePost: ProfilePost): ProfilePost {
        val postDocumentReference = if (profilePost.id > 0) {
            firestore.collection(FirestoreCollections.PROFILE_POSTS).document(profilePost.id.toString())
        } else {
            firestore.collection(FirestoreCollections.PROFILE_POSTS).document()
        }
        val resolvedId = profilePost.id.takeIf { it > 0 } ?: stableLongFromId(postDocumentReference.id)
        val resolvedPost = profilePost.copy(id = resolvedId)
        val identityCandidates = resolveUserIdentityCandidates(resolvedPost.userId).toList()
        runCatching {
            Tasks.await(
                postDocumentReference.set(
                    mapOf(
                        FirestoreFields.LOCAL_ID to resolvedPost.id,
                        FirestoreFields.USER_ID to resolvedPost.userId,
                        FirestoreFields.OWNER_IDENTITY_IDS to identityCandidates,
                        FirestoreFields.CAPTION to resolvedPost.caption,
                        FirestoreFields.TAGGED_VENUE_ID to resolvedPost.taggedVenueId,
                        FirestoreFields.TAGGED_VENUE_NAME to resolvedPost.taggedVenueName,
                        FirestoreFields.CREATED_AT to resolvedPost.createdAt
                    )
                )
            )
        }.onFailure { error ->
            Log.e(
                TAG,
                "${LogMessages.PROFILE_POST_LOCAL_FALLBACK} userId=${resolvedPost.userId}",
                error
            )
        }
        safeInsert(resolvedPost)
        return resolvedPost
    }

    suspend fun update(profilePost: ProfilePost) {
        add(profilePost)
    }

    suspend fun delete(profilePost: ProfilePost) {
        runCatching {
            val matchingPostQuerySnapshot = Tasks.await(
                firestore.collection(FirestoreCollections.PROFILE_POSTS)
                    .whereEqualTo(FirestoreFields.LOCAL_ID, profilePost.id)
                    .get()
            )
            matchingPostQuerySnapshot.documents.forEach { postDocument ->
                Tasks.await(postDocument.reference.delete())
            }
        }
        profilePostDao.delete(profilePost)
    }

    suspend fun syncFromFirebase(): List<ProfilePost> {
        val postDocuments = runCatching {
            Tasks.await(firestore.collection(FirestoreCollections.PROFILE_POSTS).get(Source.SERVER)).documents
        }.getOrDefault(emptyList())
        val mapped = postDocuments.mapNotNull { mapPostDocument(it) }.sortedByDescending { it.createdAt }
        mapped.forEach { safeInsert(it) }
        return mapped
    }

    private fun mapPostDocument(postDocument: com.google.firebase.firestore.DocumentSnapshot): ProfilePost? {
        val userId = postDocument.getString(FirestoreFields.USER_ID) ?: return null
        val createdAt = postDocument.getLong(FirestoreFields.CREATED_AT) ?: System.currentTimeMillis()
        val localId = postDocument.getLong(FirestoreFields.LOCAL_ID) ?: stableLongFromId(postDocument.id)
        return ProfilePost(
            id = localId,
            userId = userId,
            caption = postDocument.getString(FirestoreFields.CAPTION),
            taggedVenueId = postDocument.getString(FirestoreFields.TAGGED_VENUE_ID),
            taggedVenueName = postDocument.getString(FirestoreFields.TAGGED_VENUE_NAME),
            createdAt = createdAt
        )
    }

    private fun stableLongFromId(rawId: String): Long {
        return rawId.hashCode().toLong() and 0x7fffffff
    }

    private suspend fun safeInsert(post: ProfilePost) {
        // Firestore is source-of-truth; local cache write failures should not block post flows.
        runCatching { profilePostDao.insert(post) }
    }

    private suspend fun fetchCoverPhotoUrlsFromRemote(profilePostIds: List<Long>): Map<Long, String> {
        if (profilePostIds.isEmpty()) return emptyMap()
        val firstCoverByPostId = linkedMapOf<Long, String>()
        profilePostIds.distinct().chunked(10).forEach { chunk ->
            val photoDocuments = runCatching {
                Tasks.await(
                    firestore.collection(FirestoreCollections.PHOTOS)
                        .whereIn(FirestoreFields.PROFILE_POST_ID, chunk)
                        .get(Source.SERVER)
                ).documents
            }.getOrDefault(emptyList())

            photoDocuments.forEach { photoDocument ->
                val postId = photoDocument.getLong(FirestoreFields.PROFILE_POST_ID) ?: return@forEach
                if (firstCoverByPostId.containsKey(postId)) return@forEach
                val cover = photoDocument.getString(FirestoreFields.THUMBNAIL_URL)
                    ?: photoDocument.getString(FirestoreFields.URL)
                    ?: return@forEach
                firstCoverByPostId[postId] = cover
            }
        }
        return firstCoverByPostId
    }

    private suspend fun resolveUserIdentityCandidates(userId: String): Set<String> {
        identityCache[userId]?.let { return it }
        val ids = linkedSetOf(userId)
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
        val resolved = ids.toSet()
        identityCache[userId] = resolved
        return resolved
    }
}
