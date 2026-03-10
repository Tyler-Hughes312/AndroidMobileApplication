package com.yourapp.repository

// Prompt: "Agent 2 - add ProfilePostWithCover and getPostsWithCoverByUserId using first photo thumbnail/url."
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
    suspend fun getById(id: Long): ProfilePost? = profilePostDao.getById(id)
    suspend fun getAll(): List<ProfilePost> = profilePostDao.getAll()
    suspend fun getByUserId(userId: String): List<ProfilePost> = profilePostDao.getByUserId(userId)
    suspend fun getPostsWithCoverByUserId(userId: String): List<ProfilePostWithCover> {
        val posts = profilePostDao.getByUserId(userId)
        return posts.map { post ->
            val coverPhotoUrl = photoDao
                .getByProfilePostId(post.id)
                .firstOrNull()
                ?.let { photo -> photo.thumbnailUrl ?: photo.url }
            ProfilePostWithCover(post = post, coverPhotoUrl = coverPhotoUrl)
        }
    }
    suspend fun add(profilePost: ProfilePost) { profilePostDao.insert(profilePost) }
    suspend fun update(profilePost: ProfilePost) { profilePostDao.update(profilePost) }
    suspend fun delete(profilePost: ProfilePost) { profilePostDao.delete(profilePost) }
}
