package com.yourapp.viewmodel

// -------- AI usage (prompts) --------
// Prompt: "Create a ProfileViewModel and any UI models needed for the profile screen
//          (Instagram-style: header, posts grid, followers/following counts and lists, post detail)."
//         → Added StateFlows for profile user, posts-with-cover, followers/following, counts,
//           selected post + post photos; implemented loadProfile/loadPostDetail/clearPostDetail
//           using UserRepository, ProfilePostRepository, FriendshipRepository, and PhotoRepository.
// Prompt excerpt recorded (PROFILE_PAGE_BACKEND_PLAN.md Agent 5 dependency):
//   - UI consumes this ViewModel via collectAsState for profileUser, postsWithCover, followers/following,
//     selectedPost, and photosForSelectedPost without changing repository/ViewModel APIs.
// Prompt: "Implement Firebase-Primary Data Migration Plan"
//         → createPost now uses repository-resolved post ID from Firebase-backed write path.

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yourapp.model.Photo
import com.yourapp.model.ProfilePost
import com.yourapp.model.User
import com.yourapp.repository.FriendshipRepository
import com.yourapp.repository.PhotoRepository
import com.yourapp.repository.ProfilePostRepository
import com.yourapp.repository.ProfilePostWithCover
import com.yourapp.repository.UserRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ProfileViewModel(
    private val userRepository: UserRepository,
    private val profilePostRepository: ProfilePostRepository,
    private val friendshipRepository: FriendshipRepository,
    private val photoRepository: PhotoRepository
) : ViewModel() {

    private val _profileUser = MutableStateFlow<User?>(null)
    val profileUser: StateFlow<User?> = _profileUser.asStateFlow()

    private val _postsWithCover = MutableStateFlow<List<ProfilePostWithCover>>(emptyList())
    val postsWithCover: StateFlow<List<ProfilePostWithCover>> = _postsWithCover.asStateFlow()

    private val _followers = MutableStateFlow<List<User>>(emptyList())
    val followers: StateFlow<List<User>> = _followers.asStateFlow()

    private val _following = MutableStateFlow<List<User>>(emptyList())
    val following: StateFlow<List<User>> = _following.asStateFlow()

    private val _postCount = MutableStateFlow(0)
    val postCount: StateFlow<Int> = _postCount.asStateFlow()

    private val _followerCount = MutableStateFlow(0)
    val followerCount: StateFlow<Int> = _followerCount.asStateFlow()

    private val _followingCount = MutableStateFlow(0)
    val followingCount: StateFlow<Int> = _followingCount.asStateFlow()

    private val _selectedPost = MutableStateFlow<ProfilePost?>(null)
    val selectedPost: StateFlow<ProfilePost?> = _selectedPost.asStateFlow()

    private val _photosForSelectedPost = MutableStateFlow<List<Photo>>(emptyList())
    val photosForSelectedPost: StateFlow<List<Photo>> = _photosForSelectedPost.asStateFlow()

    fun loadProfile(profileUserId: String) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                val user = userRepository.getUserById(profileUserId)
                val posts = profilePostRepository.getPostsWithCoverByUserId(profileUserId)

                // Friendship semantics: userId follows friendId.
                val followerUsers = friendshipRepository.getFollowersOf(profileUserId)
                    .mapNotNull { userRepository.getUserById(it.userId) }
                val followingUsers = friendshipRepository.getFollowingBy(profileUserId)
                    .mapNotNull { userRepository.getUserById(it.friendId) }

                ProfileSnapshot(
                    user = user,
                    posts = posts,
                    followers = followerUsers,
                    following = followingUsers
                )
            }

            _profileUser.value = result.user
            _postsWithCover.value = result.posts
            _followers.value = result.followers
            _following.value = result.following
            _postCount.value = result.posts.size
            _followerCount.value = result.followers.size
            _followingCount.value = result.following.size
        }
    }

    fun loadPostDetail(postId: Long) {
        viewModelScope.launch {
            val detail = withContext(Dispatchers.IO) {
                val post = profilePostRepository.getById(postId)
                val photos = if (post != null) {
                    photoRepository.getByProfilePostId(postId)
                } else {
                    emptyList()
                }
                PostDetailSnapshot(post = post, photos = photos)
            }

            _selectedPost.value = detail.post
            _photosForSelectedPost.value = detail.photos
        }
    }

    fun clearPostDetail() {
        _selectedPost.value = null
        _photosForSelectedPost.value = emptyList()
    }

    fun createPost(
        profileUserId: String,
        caption: String?,
        storedImagePath: String?,
        onComplete: (Boolean) -> Unit = {}
    ) {
        viewModelScope.launch {
            val created = withContext(Dispatchers.IO) {
                val now = System.currentTimeMillis()
                val createdPost = profilePostRepository.add(
                    ProfilePost(
                        userId = profileUserId,
                        caption = caption?.trim()?.takeIf { it.isNotBlank() },
                        createdAt = now
                    )
                )
                val newPostId = createdPost.id

                if (!storedImagePath.isNullOrBlank()) {
                    photoRepository.add(
                        Photo(
                            userId = profileUserId,
                            url = storedImagePath,
                            thumbnailUrl = storedImagePath,
                            profilePostId = newPostId,
                            createdAt = now
                        )
                    )
                }
                true
            }

            if (created) loadProfile(profileUserId)
            onComplete(created)
        }
    }
}

private data class ProfileSnapshot(
    val user: User?,
    val posts: List<ProfilePostWithCover>,
    val followers: List<User>,
    val following: List<User>
)

private data class PostDetailSnapshot(
    val post: ProfilePost?,
    val photos: List<Photo>
)
