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
import android.util.Log
import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import com.yourapp.AuthDefaults
import com.yourapp.FirestoreCollections
import com.yourapp.FirestoreFields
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
    companion object {
        private const val TAG = "ProfileViewModel"
        private const val USER_RESOLVE_CACHE_TTL_MS = 60_000L
    }
    private val firestore = FirebaseFirestore.getInstance()
    private val identityCache = mutableMapOf<String, Set<String>>()
    private val userResolveCache = mutableMapOf<String, CachedUser>()
    private var latestProfileLoadToken: Long = 0L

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

    private val _canViewPrivateContent = MutableStateFlow(true)
    val canViewPrivateContent: StateFlow<Boolean> = _canViewPrivateContent.asStateFlow()

    private val _isViewingOwnProfile = MutableStateFlow(false)
    val isViewingOwnProfile: StateFlow<Boolean> = _isViewingOwnProfile.asStateFlow()

    private val _isFollowingProfile = MutableStateFlow(false)
    val isFollowingProfile: StateFlow<Boolean> = _isFollowingProfile.asStateFlow()

    private val _hasPendingFollowRequest = MutableStateFlow(false)
    val hasPendingFollowRequest: StateFlow<Boolean> = _hasPendingFollowRequest.asStateFlow()

    private val _followActionInProgress = MutableStateFlow(false)
    val followActionInProgress: StateFlow<Boolean> = _followActionInProgress.asStateFlow()

    private val _selectedPost = MutableStateFlow<ProfilePost?>(null)
    val selectedPost: StateFlow<ProfilePost?> = _selectedPost.asStateFlow()

    private val _photosForSelectedPost = MutableStateFlow<List<Photo>>(emptyList())
    val photosForSelectedPost: StateFlow<List<Photo>> = _photosForSelectedPost.asStateFlow()

    fun loadProfile(profileUserId: String, viewerUserId: String? = null) {
        viewModelScope.launch {
            val startedAt = System.currentTimeMillis()
            val loadToken = ++latestProfileLoadToken
            val headerSnapshot = withContext(Dispatchers.IO) {
                val isSelf = !viewerUserId.isNullOrBlank() && viewerUserId == profileUserId
                val user = resolveUserByAnyId(profileUserId)
                val isFollowingProfile = if (viewerUserId.isNullOrBlank() || isSelf) false else isFollowing(viewerUserId, profileUserId)
                val hasPendingRequest = if (viewerUserId.isNullOrBlank() || isSelf || user == null) false
                else hasPendingFollowRequest(viewerUserId, profileUserId)
                HeaderSnapshot(
                    user = user,
                    canViewPrivateContent = canViewerSeePrivateContent(
                        viewerUserId = viewerUserId,
                        profileUserId = profileUserId,
                        profileUser = user,
                        isFollowingProfile = isFollowingProfile
                    ),
                    isViewingOwnProfile = isSelf,
                    isFollowingProfile = isFollowingProfile,
                    hasPendingFollowRequest = hasPendingRequest
                )
            }
            if (loadToken != latestProfileLoadToken) return@launch

            _profileUser.value = headerSnapshot.user
            _canViewPrivateContent.value = headerSnapshot.canViewPrivateContent
            _isViewingOwnProfile.value = headerSnapshot.isViewingOwnProfile
            _isFollowingProfile.value = headerSnapshot.isFollowingProfile
            _hasPendingFollowRequest.value = headerSnapshot.hasPendingFollowRequest

            // Show header quickly, then progressively populate secondary profile sections.
            _postsWithCover.value = emptyList()
            _postCount.value = 0
            _followers.value = emptyList()
            _following.value = emptyList()
            _followerCount.value = 0
            _followingCount.value = 0

            val profileIdentityCandidates = withContext(Dispatchers.IO) {
                resolveUserIdentityCandidates(profileUserId)
            }

            viewModelScope.launch {
                val followers = withContext(Dispatchers.IO) { loadFollowerUsers(profileIdentityCandidates) }
                if (loadToken != latestProfileLoadToken) return@launch
                _followers.value = followers
                _followerCount.value = followers.size
            }

            viewModelScope.launch {
                val following = withContext(Dispatchers.IO) { loadFollowingUsers(profileIdentityCandidates) }
                if (loadToken != latestProfileLoadToken) return@launch
                _following.value = following
                _followingCount.value = following.size
            }

            viewModelScope.launch {
                val posts = withContext(Dispatchers.IO) {
                    if (headerSnapshot.canViewPrivateContent) {
                        profilePostRepository.getPostsWithCoverByUserId(profileUserId)
                    } else {
                        emptyList()
                    }
                }
                if (loadToken != latestProfileLoadToken) return@launch
                _postsWithCover.value = posts
                _postCount.value = posts.size
                Log.d(TAG, "loadProfile completed in ${System.currentTimeMillis() - startedAt}ms (posts=${posts.size})")
            }
        }
    }

    fun followProfile(profileUserId: String, viewerUserId: String) {
        if (profileUserId == viewerUserId) return
        if (_followActionInProgress.value) return
        viewModelScope.launch {
            _followActionInProgress.value = true
            withContext(Dispatchers.IO) {
                runCatching {
                    val now = System.currentTimeMillis()
                    val targetUser = resolveUserByAnyId(profileUserId) ?: return@runCatching
                    val viewerRuleUserId = resolveRuleIdentityUserId(viewerUserId) ?: return@runCatching
                    val targetRuleUserId = resolveRuleIdentityUserId(targetUser.id) ?: return@runCatching

                    if (targetUser.isPrivate) {
                        val requestId = "${viewerRuleUserId}_${targetRuleUserId}"
                        Tasks.await(
                            firestore.collection(FirestoreCollections.FRIEND_REQUESTS)
                                .document(requestId)
                                .set(
                                    mapOf(
                                        FirestoreFields.FROM_USER_ID to viewerRuleUserId,
                                        FirestoreFields.TO_USER_ID to targetRuleUserId,
                                        FirestoreFields.ACCEPTED to false,
                                        FirestoreFields.CREATED_AT to now,
                                        FirestoreFields.UPDATED_AT to now
                                    ),
                                    SetOptions.merge()
                                )
                        )
                    } else {
                        val friendshipId = "${viewerRuleUserId}_${targetRuleUserId}"
                        Tasks.await(
                            firestore.collection(FirestoreCollections.FRIENDSHIPS)
                                .document(friendshipId)
                                .set(
                                    mapOf(
                                        FirestoreFields.USER_ID to viewerRuleUserId,
                                        FirestoreFields.FRIEND_ID to targetRuleUserId,
                                        FirestoreFields.CREATED_AT to now
                                    ),
                                    SetOptions.merge()
                                )
                        )
                    }
                }
            }
            loadProfile(profileUserId, viewerUserId)
            _followActionInProgress.value = false
        }
    }

    fun unfollowProfile(profileUserId: String, viewerUserId: String) {
        if (profileUserId == viewerUserId) return
        if (_followActionInProgress.value) return
        viewModelScope.launch {
            _followActionInProgress.value = true
            withContext(Dispatchers.IO) {
                runCatching {
                    val targetUser = resolveUserByAnyId(profileUserId) ?: return@runCatching
                    val viewerRuleUserId = resolveRuleIdentityUserId(viewerUserId) ?: return@runCatching
                    val targetRuleUserId = resolveRuleIdentityUserId(targetUser.id) ?: return@runCatching

                    val friendshipId = "${viewerRuleUserId}_${targetRuleUserId}"
                    runCatching {
                        Tasks.await(
                            firestore.collection(FirestoreCollections.FRIENDSHIPS)
                                .document(friendshipId)
                                .delete()
                        )
                    }

                    runCatching {
                        val matchingFriendshipDocuments = Tasks.await(
                            firestore.collection(FirestoreCollections.FRIENDSHIPS)
                                .whereEqualTo(FirestoreFields.USER_ID, viewerRuleUserId)
                                .whereEqualTo(FirestoreFields.FRIEND_ID, targetRuleUserId)
                                .get(Source.SERVER)
                        ).documents
                        matchingFriendshipDocuments.forEach { friendshipDocument ->
                            Tasks.await(friendshipDocument.reference.delete())
                        }
                    }

                    val requestId = "${viewerRuleUserId}_${targetRuleUserId}"
                    runCatching {
                        Tasks.await(
                            firestore.collection(FirestoreCollections.FRIEND_REQUESTS)
                                .document(requestId)
                                .delete()
                        )
                    }
                    runCatching {
                        val matchingRequestDocuments = Tasks.await(
                            firestore.collection(FirestoreCollections.FRIEND_REQUESTS)
                                .whereEqualTo(FirestoreFields.FROM_USER_ID, viewerRuleUserId)
                                .whereEqualTo(FirestoreFields.TO_USER_ID, targetRuleUserId)
                                .whereEqualTo(FirestoreFields.ACCEPTED, false)
                                .get(Source.SERVER)
                        ).documents
                        matchingRequestDocuments.forEach { requestDocument ->
                            Tasks.await(requestDocument.reference.delete())
                        }
                    }
                }
            }
            loadProfile(profileUserId, viewerUserId)
            _followActionInProgress.value = false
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
        taggedVenueId: String?,
        taggedVenueName: String?,
        storedImagePaths: List<String>,
        onComplete: (Boolean) -> Unit = {}
    ) {
        viewModelScope.launch {
            val createdPostWithCover = withContext(Dispatchers.IO) {
                val now = System.currentTimeMillis()
                val createdPost = runCatching {
                    profilePostRepository.add(
                        ProfilePost(
                            userId = profileUserId,
                            caption = caption?.trim()?.takeIf { it.isNotBlank() },
                            taggedVenueId = taggedVenueId?.trim()?.takeIf { it.isNotBlank() },
                            taggedVenueName = taggedVenueName?.trim()?.takeIf { it.isNotBlank() },
                            createdAt = now
                        )
                    )
                }.onFailure { error ->
                    Log.e(TAG, "Failed to create profile post for user=$profileUserId", error)
                }.getOrNull()

                if (createdPost == null) {
                    null
                } else {
                    if (storedImagePaths.isNotEmpty()) {
                        storedImagePaths.forEachIndexed { index, storedImagePath ->
                            runCatching {
                                photoRepository.add(
                                    Photo(
                                        userId = profileUserId,
                                        url = storedImagePath,
                                        thumbnailUrl = storedImagePath,
                                        profilePostId = createdPost.id,
                                        createdAt = now + index
                                    )
                                )
                            }.onFailure { error ->
                                Log.e(TAG, "Post created but failed to attach photo metadata", error)
                            }
                        }
                    }
                    ProfilePostWithCover(
                        post = createdPost,
                        coverPhotoUrl = storedImagePaths.firstOrNull()
                    )
                }
            }
            val created = createdPostWithCover != null

            if (created) {
                val optimisticPost = createdPostWithCover!!
                _postsWithCover.value = listOf(optimisticPost) + _postsWithCover.value
                _postCount.value = _postsWithCover.value.size
                // Refresh as self-view so private-profile visibility does not hide newly created posts.
                loadProfile(profileUserId, viewerUserId = profileUserId)
            }
            onComplete(created)
        }
    }

    fun deletePost(
        profileUserId: String,
        postId: Long,
        viewerUserId: String? = null,
        onComplete: (Boolean) -> Unit = {}
    ) {
        viewModelScope.launch {
            val deleted = withContext(Dispatchers.IO) {
                runCatching {
                    val targetPost = profilePostRepository.getById(postId) ?: return@runCatching false
                    val postPhotos = photoRepository.getByProfilePostId(postId)
                    postPhotos.forEach { photoRepository.delete(it) }

                    runCatching {
                        val likeDocuments = Tasks.await(
                            firestore.collection(FirestoreCollections.POST_LIKES)
                                .whereEqualTo(FirestoreFields.PROFILE_POST_ID, postId)
                                .get(Source.SERVER)
                        ).documents
                        likeDocuments.forEach { likeDocument ->
                            Tasks.await(likeDocument.reference.delete())
                        }
                    }

                    runCatching {
                        val commentDocuments = Tasks.await(
                            firestore.collection(FirestoreCollections.POST_COMMENTS)
                                .whereEqualTo(FirestoreFields.PROFILE_POST_ID, postId)
                                .get(Source.SERVER)
                        ).documents
                        commentDocuments.forEach { commentDocument ->
                            Tasks.await(commentDocument.reference.delete())
                        }
                    }

                    profilePostRepository.delete(targetPost)
                    true
                }.onFailure { error ->
                    Log.e(TAG, "Failed to delete profile post id=$postId", error)
                }.getOrDefault(false)
            }

            if (deleted) {
                _postsWithCover.value = _postsWithCover.value.filterNot { it.post.id == postId }
                _postCount.value = _postsWithCover.value.size
                if (_selectedPost.value?.id == postId) {
                    clearPostDetail()
                }
                loadProfile(profileUserId = profileUserId, viewerUserId = viewerUserId)
            }
            onComplete(deleted)
        }
    }

    private suspend fun isFollowing(currentUserId: String, targetUserId: String): Boolean {
        val selfIds = resolveUserIdentityCandidates(currentUserId)
        val targetIds = resolveUserIdentityCandidates(targetUserId)
        val followsViaFriendship = selfIds.any { selfId ->
            targetIds.any { targetId ->
                runCatching {
                    Tasks.await(
                        firestore.collection(FirestoreCollections.FRIENDSHIPS)
                            .whereEqualTo(FirestoreFields.USER_ID, selfId)
                            .whereEqualTo(FirestoreFields.FRIEND_ID, targetId)
                            .limit(1)
                            .get(Source.SERVER)
                    ).documents.isNotEmpty()
                }.getOrDefault(false)
            }
        }
        if (followsViaFriendship) return true
        return selfIds.any { selfId ->
            targetIds.any { targetId ->
                runCatching {
                    Tasks.await(
                        firestore.collection(FirestoreCollections.FRIEND_REQUESTS)
                            .whereEqualTo(FirestoreFields.FROM_USER_ID, selfId)
                            .whereEqualTo(FirestoreFields.TO_USER_ID, targetId)
                            .whereEqualTo(FirestoreFields.ACCEPTED, true)
                            .limit(1)
                            .get(Source.SERVER)
                    ).documents.isNotEmpty()
                }.getOrDefault(false)
            }
        }
    }

    private suspend fun loadFollowerUsers(profileIdentities: Set<String>): List<User> {
        val followerFriendshipDocuments = profileIdentities.flatMap { profileIdentity ->
            runCatching {
                Tasks.await(
                    firestore.collection(FirestoreCollections.FRIENDSHIPS)
                        .whereEqualTo(FirestoreFields.FRIEND_ID, profileIdentity)
                        .get(Source.SERVER)
                ).documents
            }.getOrDefault(emptyList())
        }.distinctBy { it.id }
        val acceptedRequestFollowerIds = profileIdentities.flatMap { profileIdentity ->
            runCatching {
                Tasks.await(
                    firestore.collection(FirestoreCollections.FRIEND_REQUESTS)
                        .whereEqualTo(FirestoreFields.TO_USER_ID, profileIdentity)
                        .whereEqualTo(FirestoreFields.ACCEPTED, true)
                        .get(Source.SERVER)
                ).documents.mapNotNull { it.getString(FirestoreFields.FROM_USER_ID) }
            }.getOrDefault(emptyList())
        }
        val followerIds = (followerFriendshipDocuments.mapNotNull { it.getString(FirestoreFields.USER_ID) } + acceptedRequestFollowerIds).distinct()
        return resolveUsersByAnyIds(followerIds)
    }

    private suspend fun loadFollowingUsers(profileIdentities: Set<String>): List<User> {
        val followingFriendshipDocuments = profileIdentities.flatMap { profileIdentity ->
            runCatching {
                Tasks.await(
                    firestore.collection(FirestoreCollections.FRIENDSHIPS)
                        .whereEqualTo(FirestoreFields.USER_ID, profileIdentity)
                        .get(Source.SERVER)
                ).documents
            }.getOrDefault(emptyList())
        }.distinctBy { it.id }
        val acceptedRequestFollowingIds = profileIdentities.flatMap { profileIdentity ->
            runCatching {
                Tasks.await(
                    firestore.collection(FirestoreCollections.FRIEND_REQUESTS)
                        .whereEqualTo(FirestoreFields.FROM_USER_ID, profileIdentity)
                        .whereEqualTo(FirestoreFields.ACCEPTED, true)
                        .get(Source.SERVER)
                ).documents.mapNotNull { it.getString(FirestoreFields.TO_USER_ID) }
            }.getOrDefault(emptyList())
        }
        val followingIds = (followingFriendshipDocuments.mapNotNull { it.getString(FirestoreFields.FRIEND_ID) } + acceptedRequestFollowingIds).distinct()
        return resolveUsersByAnyIds(followingIds)
    }

    private suspend fun hasPendingFollowRequest(currentUserId: String, targetUserId: String): Boolean {
        val currentRuleId = resolveRuleIdentityUserId(currentUserId) ?: return false
        val targetRuleId = resolveRuleIdentityUserId(targetUserId) ?: return false
        return runCatching {
            Tasks.await(
                firestore.collection(FirestoreCollections.FRIEND_REQUESTS)
                    .whereEqualTo(FirestoreFields.FROM_USER_ID, currentRuleId)
                    .whereEqualTo(FirestoreFields.TO_USER_ID, targetRuleId)
                    .whereEqualTo(FirestoreFields.ACCEPTED, false)
                    .limit(1)
                    .get(Source.SERVER)
            ).documents.isNotEmpty()
        }.getOrDefault(false)
    }

    private suspend fun resolveUserByAnyId(userId: String): User? {
        userResolveCache[userId]?.let { cached ->
            if (System.currentTimeMillis() - cached.cachedAtMs < USER_RESOLVE_CACHE_TTL_MS) {
                return cached.user
            }
        }
        val directUserDocument = runCatching {
            Tasks.await(firestore.collection(FirestoreCollections.USERS).document(userId).get(Source.SERVER))
        }.getOrNull()
        val resolvedUserDocument = if (directUserDocument?.exists() == true) {
            directUserDocument
        } else {
            runCatching {
                Tasks.await(
                    firestore.collection(FirestoreCollections.USERS)
                        .whereEqualTo(FirestoreFields.LOCAL_USER_ID, userId)
                        .limit(1)
                        .get(Source.SERVER)
                ).documents.firstOrNull()
            }.getOrNull()
        } ?: return userRepository.getUserById(userId)

        val localId = resolvedUserDocument.getString(FirestoreFields.LOCAL_USER_ID) ?: userId
        val email = resolvedUserDocument.getString(FirestoreFields.EMAIL) ?: return userRepository.getUserById(localId)
        val mapped = User(
            id = localId,
            email = email,
            passwordHash = "firebase_auth",
            displayName = resolvedUserDocument.getString(FirestoreFields.DISPLAY_NAME),
            bio = resolvedUserDocument.getString(FirestoreFields.BIO),
            avatarUrl = resolvedUserDocument.getString(FirestoreFields.AVATAR_URL),
            isPrivate = resolvedUserDocument.getBoolean(FirestoreFields.IS_PRIVATE) ?: true,
            userType = resolvedUserDocument.getString(FirestoreFields.USER_TYPE) ?: AuthDefaults.STANDARD_USER_TYPE,
            createdAt = resolvedUserDocument.getLong(FirestoreFields.CREATED_AT) ?: System.currentTimeMillis(),
            updatedAt = resolvedUserDocument.getLong(FirestoreFields.UPDATED_AT)
        )
        cacheResolvedUser(mapped, setOf(userId, localId, resolvedUserDocument.id))
        return mapped
    }

    private suspend fun resolveUsersByAnyIds(rawIds: List<String>): List<User> {
        if (rawIds.isEmpty()) return emptyList()
        val resolvedByRawId = linkedMapOf<String, User>()
        val unresolved = mutableListOf<String>()

        rawIds.forEach { rawId ->
            val cached = userResolveCache[rawId]
            if (cached != null && System.currentTimeMillis() - cached.cachedAtMs < USER_RESOLVE_CACHE_TTL_MS) {
                resolvedByRawId[rawId] = cached.user
            } else {
                unresolved += rawId
            }
        }

        unresolved.chunked(10).forEach { chunk ->
            val docsByLocal = runCatching {
                Tasks.await(
                    firestore.collection(FirestoreCollections.USERS)
                        .whereIn(FirestoreFields.LOCAL_USER_ID, chunk)
                        .get(Source.SERVER)
                ).documents
            }.getOrDefault(emptyList())

            docsByLocal.forEach { userDocument ->
                val user = mapFirestoreUserDoc(userDocument) ?: return@forEach
                val aliases = setOfNotNull(userDocument.id, userDocument.getString(FirestoreFields.LOCAL_USER_ID))
                cacheResolvedUser(user, aliases)
                aliases.forEach { alias ->
                    if (chunk.contains(alias) && !resolvedByRawId.containsKey(alias)) {
                        resolvedByRawId[alias] = user
                    }
                }
            }
        }

        unresolved.forEach { rawId ->
            if (resolvedByRawId.containsKey(rawId)) return@forEach
            val fallback = resolveUserByAnyId(rawId) ?: return@forEach
            resolvedByRawId[rawId] = fallback
        }

        return rawIds.mapNotNull { resolvedByRawId[it] }.distinctBy { it.id }
    }

    private fun mapFirestoreUserDoc(userDocument: com.google.firebase.firestore.DocumentSnapshot): User? {
        val localId = userDocument.getString(FirestoreFields.LOCAL_USER_ID) ?: userDocument.id
        val email = userDocument.getString(FirestoreFields.EMAIL) ?: return null
        return User(
            id = localId,
            email = email,
            passwordHash = "firebase_auth",
            displayName = userDocument.getString(FirestoreFields.DISPLAY_NAME),
            bio = userDocument.getString(FirestoreFields.BIO),
            avatarUrl = userDocument.getString(FirestoreFields.AVATAR_URL),
            isPrivate = userDocument.getBoolean(FirestoreFields.IS_PRIVATE) ?: true,
            userType = userDocument.getString(FirestoreFields.USER_TYPE) ?: AuthDefaults.STANDARD_USER_TYPE,
            createdAt = userDocument.getLong(FirestoreFields.CREATED_AT) ?: System.currentTimeMillis(),
            updatedAt = userDocument.getLong(FirestoreFields.UPDATED_AT)
        )
    }

    private fun cacheResolvedUser(user: User, aliases: Set<String>) {
        val now = System.currentTimeMillis()
        aliases.filter { it.isNotBlank() }.forEach { alias ->
            userResolveCache[alias] = CachedUser(user = user, cachedAtMs = now)
        }
    }

    private suspend fun resolveUserIdentityCandidates(userId: String): Set<String> {
        identityCache[userId]?.let { return it }
        val ids = mutableSetOf(userId)
        val directDoc = runCatching {
            Tasks.await(firestore.collection(FirestoreCollections.USERS).document(userId).get(Source.SERVER))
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
        val resolved = ids.toSet()
        identityCache[userId] = resolved
        return resolved
    }

    private suspend fun resolveRuleIdentityUserId(userId: String): String? {
        val directDoc = runCatching {
            Tasks.await(firestore.collection(FirestoreCollections.USERS).document(userId).get(Source.SERVER))
        }.getOrNull()
        if (directDoc?.exists() == true) return directDoc.id
        val byLocal = runCatching {
            Tasks.await(
                firestore.collection(FirestoreCollections.USERS)
                    .whereEqualTo(FirestoreFields.LOCAL_USER_ID, userId)
                    .limit(1)
                    .get(Source.SERVER)
            ).documents.firstOrNull()
        }.getOrNull()
        return byLocal?.id
    }

    private suspend fun resolveCanonicalLocalUserId(userId: String): String? {
        val directDoc = runCatching {
            Tasks.await(firestore.collection(FirestoreCollections.USERS).document(userId).get(Source.SERVER))
        }.getOrNull()
        if (directDoc?.exists() == true) {
            return directDoc.getString(FirestoreFields.LOCAL_USER_ID) ?: directDoc.id
        }
        val byLocal = runCatching {
            Tasks.await(
                firestore.collection(FirestoreCollections.USERS)
                    .whereEqualTo(FirestoreFields.LOCAL_USER_ID, userId)
                    .limit(1)
                    .get(Source.SERVER)
            ).documents.firstOrNull()
        }.getOrNull()
        return byLocal?.getString(FirestoreFields.LOCAL_USER_ID) ?: byLocal?.id
    }
}

internal fun canViewerSeePrivateContent(
    viewerUserId: String?,
    profileUserId: String,
    profileUser: User?,
    isFollowingProfile: Boolean
): Boolean = when {
    viewerUserId.isNullOrBlank() -> false
    viewerUserId == profileUserId -> true
    profileUser == null -> false
    !profileUser.isPrivate -> true
    else -> isFollowingProfile
}

private data class HeaderSnapshot(
    val user: User?,
    val canViewPrivateContent: Boolean,
    val isViewingOwnProfile: Boolean,
    val isFollowingProfile: Boolean,
    val hasPendingFollowRequest: Boolean
)

private data class PostDetailSnapshot(
    val post: ProfilePost?,
    val photos: List<Photo>
)

private data class CachedUser(
    val user: User,
    val cachedAtMs: Long
)
