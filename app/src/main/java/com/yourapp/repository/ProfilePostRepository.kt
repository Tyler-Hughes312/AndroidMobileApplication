package com.yourapp.repository

// Prompt: "Agent 2 - add ProfilePostWithCover and getPostsWithCoverByUserId using first photo thumbnail/url."
// Prompt: "Implement Firebase-Primary Data Migration Plan" for profile post metadata:
//         Firestore-primary persistence with Room cache and existing UI contracts preserved.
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
    private val firestore by lazy { FirebaseFirestore.getInstance() }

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
            profilePostDao.insert(remote)
            return remote
        }
        return profilePostDao.getById(id)
    }

    suspend fun getAll(): List<ProfilePost> {
        val remote = syncFromFirebase()
        return if (remote.isNotEmpty()) remote else profilePostDao.getAll()
    }

    suspend fun getByUserId(userId: String): List<ProfilePost> {
        val docs = runCatching {
            Tasks.await(
                firestore.collection("profile_posts")
                    .whereEqualTo("userId", userId)
                    .get(Source.SERVER)
            ).documents
        }.getOrDefault(emptyList())
        val mapped = docs.mapNotNull { mapPostDoc(it) }.sortedByDescending { it.createdAt }
        mapped.forEach { profilePostDao.insert(it) }
        return if (mapped.isNotEmpty()) mapped else profilePostDao.getByUserId(userId)
    }

    suspend fun getPostsWithCoverByUserId(userId: String): List<ProfilePostWithCover> {
        val posts = getByUserId(userId)
        return posts.map { post ->
            val coverPhotoUrl = photoDao
                .getByProfilePostId(post.id)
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
        runCatching {
            Tasks.await(
                docRef.set(
                    mapOf(
                        "localId" to resolvedPost.id,
                        "userId" to resolvedPost.userId,
                        "caption" to resolvedPost.caption,
                        "createdAt" to resolvedPost.createdAt
                    )
                )
            )
        }
        profilePostDao.insert(resolvedPost)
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
        mapped.forEach { profilePostDao.insert(it) }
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
            createdAt = createdAt
        )
    }

    private fun stableLongFromId(rawId: String): Long {
        return rawId.hashCode().toLong() and 0x7fffffff
    }
}
