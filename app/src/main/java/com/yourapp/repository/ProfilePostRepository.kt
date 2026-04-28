package com.yourapp.repository

// Prompt: "Agent 2 - add ProfilePostWithCover and getPostsWithCoverByUserId using first photo thumbnail/url."
// Prompt: "Implement Firebase-Primary Data Migration Plan" for profile post metadata:
//         Firestore-primary persistence with Room cache and existing UI contracts preserved.
import android.util.Log
import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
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
        val doc = runCatching {
            Tasks.await(
                firestore.collection("profile_posts")
                    .whereEqualTo("localId", id)
                    .limit(1)
                    .get(Source.SERVER)
            ).documents.firstOrNull()
        }.getOrNull()
        val remote = doc?.let { mapPostDoc(it) }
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
        val docsByLegacyField = identities.flatMap { identity ->
            runCatching {
                Tasks.await(
                    firestore.collection("profile_posts")
                        .whereEqualTo("userId", identity)
                        .get(Source.SERVER)
                ).documents
            }.getOrDefault(emptyList())
        }
        val docsByOwnerIds = identities.flatMap { identity ->
            runCatching {
                Tasks.await(
                    firestore.collection("profile_posts")
                        .whereArrayContains("ownerIdentityIds", identity)
                        .get(Source.SERVER)
                ).documents
            }.getOrDefault(emptyList())
        }
        val docs = (docsByLegacyField + docsByOwnerIds).distinctBy { it.id }
        val mapped = docs.mapNotNull { mapPostDoc(it) }.sortedByDescending { it.createdAt }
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

    suspend fun getPostsWithCoverByTaggedVenueId(venueId: String): List<ProfilePostWithCover> {
        val trimmedVenueId = venueId.trim()
        if (trimmedVenueId.isBlank()) return emptyList()
        val docs = runCatching {
            Tasks.await(
                firestore.collection("profile_posts")
                    .whereEqualTo("taggedVenueId", trimmedVenueId)
                    .get(Source.SERVER)
            ).documents
        }.getOrDefault(emptyList())
        val mapped = docs.mapNotNull { mapPostDoc(it) }.sortedByDescending { it.createdAt }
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
        val docRef = if (profilePost.id > 0) {
            firestore.collection("profile_posts").document(profilePost.id.toString())
        } else {
            firestore.collection("profile_posts").document()
        }
        val resolvedId = profilePost.id.takeIf { it > 0 } ?: stableLongFromId(docRef.id)
        val resolvedPost = profilePost.copy(id = resolvedId)
        val identityCandidates = resolveUserIdentityCandidates(resolvedPost.userId).toList()
        runCatching {
            Tasks.await(
                docRef.set(
                    mapOf(
                        "localId" to resolvedPost.id,
                        "userId" to resolvedPost.userId,
                        "ownerIdentityIds" to identityCandidates,
                        "caption" to resolvedPost.caption,
                        "taggedVenueId" to resolvedPost.taggedVenueId,
                        "taggedVenueName" to resolvedPost.taggedVenueName,
                        "createdAt" to resolvedPost.createdAt
                    )
                )
            )
        }.onFailure { error ->
            Log.e(
                TAG,
                "Firestore write failed for profile post; keeping local copy. userId=${resolvedPost.userId}",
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
            val docs = Tasks.await(
                firestore.collection("profile_posts")
                    .whereEqualTo("localId", profilePost.id)
                    .get()
            )
            docs.documents.forEach { doc -> Tasks.await(doc.reference.delete()) }
        }
        profilePostDao.delete(profilePost)
    }

    suspend fun syncFromFirebase(): List<ProfilePost> {
        val docs = runCatching {
            Tasks.await(firestore.collection("profile_posts").get(Source.SERVER)).documents
        }.getOrDefault(emptyList())
        val mapped = docs.mapNotNull { mapPostDoc(it) }.sortedByDescending { it.createdAt }
        mapped.forEach { safeInsert(it) }
        return mapped
    }

    private fun mapPostDoc(doc: com.google.firebase.firestore.DocumentSnapshot): ProfilePost? {
        val userId = doc.getString("userId") ?: return null
        val createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis()
        val localId = doc.getLong("localId") ?: stableLongFromId(doc.id)
        return ProfilePost(
            id = localId,
            userId = userId,
            caption = doc.getString("caption"),
            taggedVenueId = doc.getString("taggedVenueId"),
            taggedVenueName = doc.getString("taggedVenueName"),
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
            val docs = runCatching {
                Tasks.await(
                    firestore.collection("photos")
                        .whereIn("profilePostId", chunk)
                        .get(Source.SERVER)
                ).documents
            }.getOrDefault(emptyList())

            docs.forEach { doc ->
                val postId = doc.getLong("profilePostId") ?: return@forEach
                if (firstCoverByPostId.containsKey(postId)) return@forEach
                val cover = doc.getString("thumbnailUrl") ?: doc.getString("url") ?: return@forEach
                firstCoverByPostId[postId] = cover
            }
        }
        return firstCoverByPostId
    }

    private suspend fun resolveUserIdentityCandidates(userId: String): Set<String> {
        identityCache[userId]?.let { return it }
        val ids = linkedSetOf(userId)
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
        val resolved = ids.toSet()
        identityCache[userId] = resolved
        return resolved
    }
}
