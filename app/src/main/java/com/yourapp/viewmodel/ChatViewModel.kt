package com.yourapp.viewmodel

// -------- AI usage (prompts) --------
// Prompt: "build out the chatviewmodel using all 3 chat models" / "backend and MVVM for the chats is built out"
//         → Full ChatViewModel with ChatThreadRepository, ChatParticipantRepository, ChatMessageRepository, UserRepository;
//         loadThreads, createThread, selectThread, messages/participants/threads StateFlows, sendMessage, deleteMessage,
//         deleteThread, addParticipantToThread, removeParticipantFromThread; ChatThreadWithOther; ChatViewModelFactory.
// Prompt: "+ button new chat; allow group chats" → createGroupThread(creatorId, participantIds); ChatThreadWithOther.otherParticipants for 1:1 and group list display.

import android.app.Application
import android.net.Uri
import android.util.Log
import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.SetOptions
import com.google.firebase.storage.FirebaseStorage
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.yourapp.AuthDefaults
import com.yourapp.ChatMediaPreviewLabels
import com.yourapp.ChatMessageTypes
import com.yourapp.ChatSearchStatusMessages
import com.yourapp.FirestoreCollections
import com.yourapp.FirestoreFields
import com.yourapp.database.NightlifeApplication
import com.yourapp.model.ChatMessage
import com.yourapp.model.ChatParticipant
import com.yourapp.model.ChatThread
import com.yourapp.model.User
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** UI model: a thread plus the other participant(s) for list display. 1:1 = one user, group = multiple. */
data class ChatThreadWithOther(
    val thread: ChatThread,
    val otherParticipants: List<User>,
    val unreadCount: Int = 0,
    val isNewForCurrentUser: Boolean = false,
    val lastMessagePreview: String = "",
    val lastMessageType: String = ChatMessageTypes.TEXT
)

data class PendingFriendRequestUi(
    val requestDocId: String,
    val fromUserId: String,
    val fromUserDisplayName: String,
    val fromUserEmail: String
)

class ChatViewModel(
    private val firestore: FirebaseFirestore,
    private val storage: FirebaseStorage
) : ViewModel() {
    companion object {
        private const val USER_DIRECTORY_CACHE_TTL_MS = 30_000L
        private const val CHAT_MESSAGES_PAGE_SIZE = 50L
        private const val CHAT_SEARCH_DEBOUNCE_MS = 250L
        private const val TAG = "ChatViewModelPerf"
    }

    private val _threads = MutableStateFlow<List<ChatThreadWithOther>>(emptyList())
    val threads: StateFlow<List<ChatThreadWithOther>> = _threads.asStateFlow()

    private val _currentThread = MutableStateFlow<ChatThread?>(null)
    val currentThread: StateFlow<ChatThread?> = _currentThread.asStateFlow()

    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _participants = MutableStateFlow<List<ChatParticipant>>(emptyList())
    val participants: StateFlow<List<ChatParticipant>> = _participants.asStateFlow()
    private val _participantDisplayNames = MutableStateFlow<Map<String, String>>(emptyMap())
    val participantDisplayNames: StateFlow<Map<String, String>> = _participantDisplayNames.asStateFlow()

    private val _selectedThreadId = MutableStateFlow<Long?>(null)
    val selectedThreadId: StateFlow<Long?> = _selectedThreadId.asStateFlow()

    /** Set after createThread so UI can open the new thread; consume after use. */
    private val _lastCreatedThreadId = MutableStateFlow<Long?>(null)
    val lastCreatedThreadId: StateFlow<Long?> = _lastCreatedThreadId.asStateFlow()

    private val _searchedUsers = MutableStateFlow<List<User>>(emptyList())
    val searchedUsers: StateFlow<List<User>> = _searchedUsers.asStateFlow()

    private val _friendIds = MutableStateFlow<Set<String>>(emptySet())
    val friendIds: StateFlow<Set<String>> = _friendIds.asStateFlow()

    private val _userSearchStatus = MutableStateFlow<String?>(null)
    val userSearchStatus: StateFlow<String?> = _userSearchStatus.asStateFlow()

    private val _pendingFriendRequests = MutableStateFlow<List<PendingFriendRequestUi>>(emptyList())
    val pendingFriendRequests: StateFlow<List<PendingFriendRequestUi>> = _pendingFriendRequests.asStateFlow()

    private val _outgoingPendingRequestIds = MutableStateFlow<Set<String>>(emptySet())
    val outgoingPendingRequestIds: StateFlow<Set<String>> = _outgoingPendingRequestIds.asStateFlow()

    private val threadDocIdByLocalId = mutableMapOf<Long, String>()
    private var currentSelectedThreadDocId: String? = null
    private val userMemoryCache = mutableMapOf<String, User>()
    private var userDirectoryCache: List<User> = emptyList()
    private var userDirectoryCacheAtMs: Long = 0L
    private var chatSearchJob: Job? = null

    fun loadThreads(userId: String) {
        viewModelScope.launch {
            val startedAt = System.currentTimeMillis()
            val result = withContext(Dispatchers.IO) {
                val selfIds = resolveUserIdentityCandidates(userId)
                val threadDocuments = selfIds.flatMap { identity ->
                    runCatching {
                        Tasks.await(
                            firestore.collection(FirestoreCollections.CHAT_THREADS)
                                .whereArrayContains(FirestoreFields.PARTICIPANT_IDS, identity)
                                .get()
                        ).documents
                    }.getOrDefault(emptyList())
                }.distinctBy { it.id }

                val allOtherParticipantIds = threadDocuments.flatMap { threadDocument ->
                    ((threadDocument.get(FirestoreFields.PARTICIPANT_IDS) as? List<*>)?.mapNotNull { it as? String } ?: emptyList())
                        .filter { !selfIds.contains(it) }
                }.distinct()
                val prefetchedUsers = allOtherParticipantIds
                    .map { participantId -> async { participantId to fetchAndCacheUserById(participantId) } }
                    .awaitAll()
                    .toMap()

                threadDocuments.mapNotNull { threadDocument ->
                    val participantIds = (threadDocument.get(FirestoreFields.PARTICIPANT_IDS) as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
                    val createdAt = threadDocument.getLong(FirestoreFields.CREATED_AT) ?: System.currentTimeMillis()
                    val updatedAt = threadDocument.getLong(FirestoreFields.UPDATED_AT)
                    val unreadCounts = ((threadDocument.get(FirestoreFields.UNREAD_COUNTS) as? Map<*, *>) ?: emptyMap<Any, Any>())
                        .mapNotNull { (participantIdKey, unreadCountValue) ->
                            (participantIdKey as? String)?.let { key -> key to ((unreadCountValue as? Number)?.toInt() ?: 0) }
                        }
                        .toMap()
                    val newThreadFor = ((threadDocument.get(FirestoreFields.NEW_THREAD_FOR) as? List<*>) ?: emptyList<Any>())
                        .mapNotNull { it as? String }
                    val lastMessageType = threadDocument.getString(FirestoreFields.LAST_MESSAGE_TYPE) ?: ChatMessageTypes.TEXT
                    val lastMessagePreview = threadDocument.getString(FirestoreFields.LAST_MESSAGE_PREVIEW) ?: ""
                    val localThreadId = stableLongFromId(threadDocument.id)
                    threadDocIdByLocalId[localThreadId] = threadDocument.id

                    val otherParticipants = participantIds
                        .filter { !selfIds.contains(it) }
                        .mapNotNull { participantId -> prefetchedUsers[participantId] }

                    ChatThreadWithOther(
                        thread = ChatThread(id = localThreadId, createdAt = createdAt, updatedAt = updatedAt),
                        otherParticipants = otherParticipants,
                        unreadCount = resolveUnreadCountForUser(unreadCounts, selfIds),
                        isNewForCurrentUser = containsAnyIdentity(newThreadFor, selfIds),
                        lastMessagePreview = lastMessagePreview,
                        lastMessageType = lastMessageType
                    )
                }
            }
            _threads.value = result
            Log.d(TAG, "loadThreads completed in ${System.currentTimeMillis() - startedAt}ms (threads=${result.size})")
            loadFriendIds(userId)
        }
    }

    fun createThread(userId1: String, userId2: String) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    if (!canStartDirectChat(userId1, userId2)) {
                        return@runCatching CreateThreadResult.NotAllowed
                    }
                    val now = System.currentTimeMillis()
                    val user1Ids = resolveUserIdentityCandidates(userId1)
                    val user2Ids = resolveUserIdentityCandidates(userId2)
                    val existing = user1Ids.flatMap { identity ->
                        runCatching {
                            Tasks.await(
                                firestore.collection(FirestoreCollections.CHAT_THREADS)
                                    .whereArrayContains(FirestoreFields.PARTICIPANT_IDS, identity)
                                    .get()
                            ).documents
                        }.getOrDefault(emptyList())
                    }.distinctBy { it.id }.firstOrNull { threadDocument ->
                        val participants = (threadDocument.get(FirestoreFields.PARTICIPANT_IDS) as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
                        participants.size == 2 &&
                            participants.any { user1Ids.contains(it) } &&
                            participants.any { user2Ids.contains(it) }
                    }

                    val threadDocId = if (existing != null) {
                        existing.id
                    } else {
                        val newDoc = firestore.collection(FirestoreCollections.CHAT_THREADS).document()
                        Tasks.await(
                            newDoc.set(
                                mapOf(
                                    FirestoreFields.PARTICIPANT_IDS to listOf(userId1, userId2),
                                    FirestoreFields.CREATED_AT to now,
                                    FirestoreFields.UPDATED_AT to now,
                                    FirestoreFields.UNREAD_COUNTS to mapOf(userId1 to 0, userId2 to 0),
                                    FirestoreFields.NEW_THREAD_FOR to listOf(userId2),
                                    FirestoreFields.LAST_MESSAGE_TYPE to ChatMessageTypes.TEXT,
                                    FirestoreFields.LAST_MESSAGE_PREVIEW to ""
                                )
                            )
                        )
                        newDoc.id
                    }

                    val localThreadId = stableLongFromId(threadDocId)
                    threadDocIdByLocalId[localThreadId] = threadDocId
                    CreateThreadResult.Success(localThreadId)
                }.getOrElse { error ->
                    CreateThreadResult.Error(toFriendlyFirestoreError(error))
                }
            }
            when (result) {
                CreateThreadResult.NotAllowed -> {
                    _userSearchStatus.value = ChatSearchStatusMessages.MESSAGE_APPROVED_FRIENDS_OR_PUBLIC_ONLY
                }
                is CreateThreadResult.Error -> {
                    _userSearchStatus.value = result.message
                }
                is CreateThreadResult.Success -> {
                    _lastCreatedThreadId.value = result.localThreadId
                    loadThreads(userId1)
                }
            }
        }
    }

    /** Creates a group thread with creator + all participant ids. */
    fun createGroupThread(creatorId: String, participantIds: List<String>) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val now = System.currentTimeMillis()
                    val allParticipants = (participantIds + creatorId).distinct()
                    val newDoc = firestore.collection(FirestoreCollections.CHAT_THREADS).document()
                    Tasks.await(
                        newDoc.set(
                            mapOf(
                                FirestoreFields.PARTICIPANT_IDS to allParticipants,
                                FirestoreFields.CREATED_AT to now,
                                FirestoreFields.UPDATED_AT to now,
                                FirestoreFields.UNREAD_COUNTS to allParticipants.associateWith { 0 },
                                FirestoreFields.NEW_THREAD_FOR to allParticipants.filter { it != creatorId },
                                FirestoreFields.LAST_MESSAGE_TYPE to ChatMessageTypes.TEXT,
                                FirestoreFields.LAST_MESSAGE_PREVIEW to ""
                            )
                        )
                    )
                    val localThreadId = stableLongFromId(newDoc.id)
                    threadDocIdByLocalId[localThreadId] = newDoc.id
                    CreateThreadResult.Success(localThreadId)
                }.getOrElse { error ->
                    CreateThreadResult.Error(toFriendlyFirestoreError(error))
                }
            }
            when (result) {
                CreateThreadResult.NotAllowed -> Unit
                is CreateThreadResult.Error -> {
                    _userSearchStatus.value = result.message
                }
                is CreateThreadResult.Success -> {
                    _lastCreatedThreadId.value = result.localThreadId
                    loadThreads(creatorId)
                }
            }
        }
    }

    fun searchUsers(currentUserId: String?, query: String) {
        searchUsersInternal(currentUserId = currentUserId, query = query, restrictToChatEligible = false)
    }

    fun searchUsersForChat(currentUserId: String?, query: String) {
        chatSearchJob?.cancel()
        chatSearchJob = viewModelScope.launch {
            delay(CHAT_SEARCH_DEBOUNCE_MS)
            searchUsersInternal(currentUserId = currentUserId, query = query, restrictToChatEligible = true)
        }
    }

    private fun searchUsersInternal(currentUserId: String?, query: String, restrictToChatEligible: Boolean) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                val normalizedQuery = query.trim().lowercase()
                val approvedFriendIds = if (currentUserId.isNullOrBlank()) {
                    emptySet()
                } else {
                    loadApprovedFriendIds(currentUserId)
                }
                val allServerUsers = loadUserDirectory(forceRefresh = normalizedQuery.isEmpty())
                if (allServerUsers.isEmpty()) {
                    return@withContext SearchUsersResult(
                        users = emptyList(),
                        status = ChatSearchStatusMessages.FIREBASE_LOAD_FAILED
                    )
                }
                val filteredForCurrentUser = allServerUsers.filter { user ->
                    if (currentUserId.isNullOrBlank()) {
                        true
                    } else {
                        user.id != currentUserId
                    }
                }
                val matchingUsers = filteredForCurrentUser.filter { user ->
                    if (normalizedQuery.isBlank()) return@filter true
                    val name = (user.displayName ?: user.email).lowercase()
                    name.contains(normalizedQuery) || user.email.lowercase().contains(normalizedQuery)
                }
                val filtered = matchingUsers.filter { user ->
                    if (!restrictToChatEligible) {
                        true
                    } else {
                        approvedFriendIds.contains(user.id) || !user.isPrivate
                    }
                }
                val status = when {
                    filteredForCurrentUser.isEmpty() -> ChatSearchStatusMessages.NO_FIREBASE_USERS
                    filtered.isEmpty() && matchingUsers.isNotEmpty() && restrictToChatEligible ->
                        "Only approved friends and public accounts can be messaged."
                    filtered.isEmpty() && filteredForCurrentUser.isEmpty() -> ChatSearchStatusMessages.NO_OTHER_USERS
                    filtered.isEmpty() && normalizedQuery.isNotBlank() -> "No users match \"$query\"."
                    else -> null
                }
                SearchUsersResult(users = filtered, status = status)
            }
            _searchedUsers.value = result.users.sortedBy { (it.displayName ?: it.email).lowercase() }
            _userSearchStatus.value = result.status
        }
    }

    fun loadFriendIds(currentUserId: String?) {
        if (currentUserId.isNullOrBlank()) {
            _friendIds.value = emptySet()
            return
        }
        viewModelScope.launch {
            val ids = withContext(Dispatchers.IO) {
                loadApprovedFriendIds(currentUserId)
            }
            _friendIds.value = ids
        }
    }

    fun loadOutgoingPendingRequestIds(currentUserId: String?) {
        if (currentUserId.isNullOrBlank()) {
            _outgoingPendingRequestIds.value = emptySet()
            return
        }
        viewModelScope.launch {
            val ids = withContext(Dispatchers.IO) {
                resolveOutgoingPendingRequestLocalIds(currentUserId)
            }
            _outgoingPendingRequestIds.value = ids
        }
    }

    fun loadPendingFriendRequests(currentUserId: String?) {
        if (currentUserId.isNullOrBlank()) {
            _pendingFriendRequests.value = emptyList()
            return
        }
        viewModelScope.launch {
            val requests = withContext(Dispatchers.IO) {
                val selfIds = resolveUserIdentityCandidates(currentUserId)
                val pendingRequestDocuments = selfIds.flatMap { selfId ->
                    runCatching {
                        Tasks.await(
                            firestore.collection(FirestoreCollections.FRIEND_REQUESTS)
                                .whereEqualTo(FirestoreFields.TO_USER_ID, selfId)
                                .whereEqualTo(FirestoreFields.ACCEPTED, false)
                                .get(Source.SERVER)
                        ).documents
                    }.getOrDefault(emptyList())
                }.distinctBy { it.id }

                pendingRequestDocuments.mapNotNull { pendingRequestDocument ->
                    val fromUserId = pendingRequestDocument.getString(FirestoreFields.FROM_USER_ID) ?: return@mapNotNull null
                    val fromUser = fetchAndCacheUserById(fromUserId)
                    PendingFriendRequestUi(
                        requestDocId = pendingRequestDocument.id,
                        fromUserId = fromUserId,
                        fromUserDisplayName = fromUser?.displayName
                            ?: fromUser?.email?.substringBefore("@")
                            ?: ChatSearchStatusMessages.UNKNOWN_USER,
                        fromUserEmail = fromUser?.email ?: ""
                    )
                }
            }
            _pendingFriendRequests.value = requests
        }
    }

    fun approveFriendRequest(currentUserId: String, request: PendingFriendRequestUi) {
        viewModelScope.launch {
            val status = withContext(Dispatchers.IO) {
                runCatching {
                    val now = System.currentTimeMillis()
                    val requestRef = firestore.collection(FirestoreCollections.FRIEND_REQUESTS).document(request.requestDocId)
                    val requestSnapshot = Tasks.await(requestRef.get(Source.SERVER))
                    if (!requestSnapshot.exists()) {
                        return@runCatching ChatSearchStatusMessages.FOLLOW_REQUEST_MISSING
                    }

                    val toUserId = requestSnapshot.getString(FirestoreFields.TO_USER_ID)
                    val currentUserIds = resolveUserIdentityCandidates(currentUserId)
                    if (toUserId.isNullOrBlank() || !currentUserIds.contains(toUserId)) {
                        return@runCatching ChatSearchStatusMessages.APPROVE_OWN_REQUESTS_ONLY
                    }

                    if (requestSnapshot.getBoolean(FirestoreFields.ACCEPTED) == true) {
                        return@runCatching ChatSearchStatusMessages.REQUEST_ALREADY_APPROVED
                    }

                    val fromUserRuleId = requestSnapshot.getString(FirestoreFields.FROM_USER_ID)
                        ?: return@runCatching ChatSearchStatusMessages.REQUEST_MISSING_SENDER
                    val toUserRuleId = requestSnapshot.getString(FirestoreFields.TO_USER_ID)
                        ?: return@runCatching ChatSearchStatusMessages.REQUEST_MISSING_RECEIVER

                    Tasks.await(
                        requestRef.set(
                            mapOf(
                                FirestoreFields.ACCEPTED to true,
                                FirestoreFields.UPDATED_AT to now
                            ),
                            SetOptions.merge()
                        )
                    )

                    // Keep explicit friendship docs in sync; write only as current
                    // user to satisfy Firestore ownership rule on friendships.create.
                    val approverToRequesterId = "${toUserRuleId}_${fromUserRuleId}"
                    Tasks.await(
                        firestore.collection(FirestoreCollections.FRIENDSHIPS)
                            .document(approverToRequesterId)
                            .set(
                                mapOf(
                                    FirestoreFields.USER_ID to toUserRuleId,
                                    FirestoreFields.FRIEND_ID to fromUserRuleId,
                                    FirestoreFields.CREATED_AT to now
                                ),
                                SetOptions.merge()
                            )
                    )
                    ChatSearchStatusMessages.FRIEND_REQUEST_APPROVED
                }.getOrElse { error ->
                    toFriendlyFirestoreError(error)
                }
            }
            loadFriendIds(currentUserId)
            loadPendingFriendRequests(currentUserId)
            loadOutgoingPendingRequestIds(currentUserId)
            _userSearchStatus.value = status
        }
    }

    fun denyFriendRequest(currentUserId: String, request: PendingFriendRequestUi) {
        viewModelScope.launch {
            val status = withContext(Dispatchers.IO) {
                runCatching {
                    val requestRef = firestore.collection(FirestoreCollections.FRIEND_REQUESTS).document(request.requestDocId)
                    val requestSnapshot = Tasks.await(requestRef.get(Source.SERVER))
                    if (!requestSnapshot.exists()) {
                        return@runCatching ChatSearchStatusMessages.FOLLOW_REQUEST_MISSING
                    }
                    val toUserId = requestSnapshot.getString(FirestoreFields.TO_USER_ID)
                    val currentUserIds = resolveUserIdentityCandidates(currentUserId)
                    if (toUserId.isNullOrBlank() || !currentUserIds.contains(toUserId)) {
                        return@runCatching ChatSearchStatusMessages.DENY_OWN_REQUESTS_ONLY
                    }
                    Tasks.await(requestRef.delete())
                    ChatSearchStatusMessages.FRIEND_REQUEST_DENIED
                }.getOrElse { error ->
                    toFriendlyFirestoreError(error)
                }
            }
            loadPendingFriendRequests(currentUserId)
            loadOutgoingPendingRequestIds(currentUserId)
            _userSearchStatus.value = status
        }
    }

    fun addFriend(currentUserId: String, friendUserId: String) {
        if (currentUserId == friendUserId) return
        viewModelScope.launch {
            val status = withContext(Dispatchers.IO) {
                runCatching {
                    val now = System.currentTimeMillis()
                    val currentUserRuleId = resolveRuleIdentityUserId(currentUserId)
                        ?: return@runCatching ChatSearchStatusMessages.VERIFY_ACCOUNT_FAILED
                    val targetUser = fetchAndCacheUserById(friendUserId)
                    if (targetUser == null) {
                        return@runCatching ChatSearchStatusMessages.FIND_ACCOUNT_FAILED
                    }
                    val targetUserRuleId = resolveRuleIdentityUserId(targetUser.id)
                        ?: return@runCatching ChatSearchStatusMessages.VERIFY_TARGET_ACCOUNT_FAILED

                    val alreadyFriend = loadApprovedFriendIds(currentUserId).contains(targetUser.id)
                    if (alreadyFriend) {
                        return@runCatching ChatSearchStatusMessages.ALREADY_FOLLOWING
                    }

                    val outgoingRequestId = "${currentUserRuleId}_${targetUserRuleId}"
                    val outgoingRequest = runCatching {
                        Tasks.await(
                            firestore.collection(FirestoreCollections.FRIEND_REQUESTS)
                                .document(outgoingRequestId)
                                .get(Source.SERVER)
                        )
                    }.getOrNull()
                    if (outgoingRequest?.exists() == true && outgoingRequest.getBoolean(FirestoreFields.ACCEPTED) != true) {
                        return@runCatching ChatSearchStatusMessages.FOLLOW_REQUEST_ALREADY_SENT
                    }

                    val incomingRequest = runCatching {
                        Tasks.await(
                            firestore.collection(FirestoreCollections.FRIEND_REQUESTS)
                                .whereEqualTo(FirestoreFields.FROM_USER_ID, targetUserRuleId)
                                .whereEqualTo(FirestoreFields.TO_USER_ID, currentUserRuleId)
                                .whereEqualTo(FirestoreFields.ACCEPTED, false)
                                .limit(1)
                                .get(Source.SERVER)
                        ).documents.firstOrNull()
                    }.getOrNull()
                    if (incomingRequest != null) {
                        return@runCatching ChatSearchStatusMessages.INCOMING_REQUEST_ALREADY_EXISTS
                    }

                    if (targetUser.isPrivate) {
                        Tasks.await(
                            firestore.collection(FirestoreCollections.FRIEND_REQUESTS)
                                .document(outgoingRequestId)
                                .set(
                                    mapOf(
                                        FirestoreFields.FROM_USER_ID to currentUserRuleId,
                                        FirestoreFields.TO_USER_ID to targetUserRuleId,
                                        FirestoreFields.ACCEPTED to false,
                                        FirestoreFields.CREATED_AT to now,
                                        FirestoreFields.UPDATED_AT to now
                                    ),
                                    SetOptions.merge()
                                )
                        )
                        ChatSearchStatusMessages.FOLLOW_REQUEST_SENT
                    } else {
                        val forwardId = "${currentUserRuleId}_${targetUserRuleId}"
                        Tasks.await(
                            firestore.collection(FirestoreCollections.FRIENDSHIPS)
                                .document(forwardId)
                                .set(
                                    mapOf(
                                        FirestoreFields.USER_ID to currentUserRuleId,
                                        FirestoreFields.FRIEND_ID to targetUserRuleId,
                                        FirestoreFields.CREATED_AT to now
                                    )
                                )
                        )
                        ChatSearchStatusMessages.FOLLOWING_ADDED
                    }
                }.getOrElse { error ->
                    toFriendlyFirestoreError(error)
                }
            }
            loadFriendIds(currentUserId)
            loadOutgoingPendingRequestIds(currentUserId)
            _userSearchStatus.value = status
        }
    }

    fun clearLastCreatedThreadId() {
        _lastCreatedThreadId.value = null
    }

    fun selectThread(threadId: Long) {
        _selectedThreadId.value = threadId
        viewModelScope.launch {
            val threadDocId = threadDocIdByLocalId[threadId]
            currentSelectedThreadDocId = threadDocId
            val thread = withContext(Dispatchers.IO) {
                threadDocId?.let { docId ->
                    val snapshot = Tasks.await(firestore.collection(FirestoreCollections.CHAT_THREADS).document(docId).get())
                    if (!snapshot.exists()) return@let null
                    ChatThread(
                        id = threadId,
                        createdAt = snapshot.getLong(FirestoreFields.CREATED_AT) ?: System.currentTimeMillis(),
                        updatedAt = snapshot.getLong(FirestoreFields.UPDATED_AT)
                    )
                }
            }
            _currentThread.value = thread
            loadMessagesForThread(threadId)
            loadParticipantsForThread(threadId)
        }
    }

    fun openThreadForUser(threadId: Long, currentUserId: String) {
        val startedAt = System.currentTimeMillis()
        selectThread(threadId)
        viewModelScope.launch {
            runCatching {
                markThreadAsReadAndOpened(threadId, currentUserId)
            }
            updateThreadUnreadStateLocally(threadId, currentUserId)
            Log.d(TAG, "openThreadForUser completed in ${System.currentTimeMillis() - startedAt}ms")
        }
    }

    fun clearSelection() {
        _selectedThreadId.value = null
        _currentThread.value = null
        _messages.value = emptyList()
        _participants.value = emptyList()
        _participantDisplayNames.value = emptyMap()
    }

    fun loadMessagesForThread(threadId: Long) {
        viewModelScope.launch {
            val startedAt = System.currentTimeMillis()
            val list = withContext(Dispatchers.IO) {
                val threadDocId = threadDocIdByLocalId[threadId] ?: return@withContext emptyList()
                val messageQuerySnapshot = Tasks.await(
                    firestore.collection(FirestoreCollections.CHAT_THREADS)
                        .document(threadDocId)
                        .collection(FirestoreCollections.MESSAGES)
                        .orderBy(FirestoreFields.CREATED_AT)
                        .limitToLast(CHAT_MESSAGES_PAGE_SIZE)
                        .get()
                )
                messageQuerySnapshot.documents.map { messageDocument ->
                    ChatMessage(
                        id = stableLongFromId(messageDocument.id),
                        threadId = threadId,
                        senderId = messageDocument.getString(FirestoreFields.SENDER_ID).orEmpty(),
                        recipientId = messageDocument.getString(FirestoreFields.RECIPIENT_ID).orEmpty(),
                        text = messageDocument.getString(FirestoreFields.TEXT).orEmpty(),
                        type = messageDocument.getString(FirestoreFields.TYPE) ?: ChatMessageTypes.TEXT,
                        mediaUrl = messageDocument.getString(FirestoreFields.MEDIA_URL),
                        thumbnailUrl = messageDocument.getString(FirestoreFields.THUMBNAIL_URL),
                        durationMs = messageDocument.getLong("durationMs"),
                        createdAt = messageDocument.getLong(FirestoreFields.CREATED_AT) ?: System.currentTimeMillis(),
                        readAt = messageDocument.getLong(FirestoreFields.READ_AT)
                    )
                }
            }
            _messages.value = list
            Log.d(TAG, "loadMessagesForThread completed in ${System.currentTimeMillis() - startedAt}ms (messages=${list.size})")
        }
    }

    fun loadParticipantsForThread(threadId: Long) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                val threadDocId = threadDocIdByLocalId[threadId] ?: return@withContext emptyList()
                val threadSnapshot = Tasks.await(firestore.collection(FirestoreCollections.CHAT_THREADS).document(threadDocId).get())
                val participantIds = (threadSnapshot.get(FirestoreFields.PARTICIPANT_IDS) as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
                val participantList = participantIds.mapIndexed { participantIndex, participantUserId ->
                    val resolvedUser = fetchAndCacheUserById(participantUserId)
                    val displayName = resolvedUser?.displayName
                        ?: resolvedUser?.email?.substringBefore("@")
                        ?: participantUserId
                    participantUserId to Pair(
                        ChatParticipant(
                            id = participantIndex.toLong(),
                            threadId = threadId,
                            userId = participantUserId,
                            joinedAt = threadSnapshot.getLong(FirestoreFields.CREATED_AT) ?: System.currentTimeMillis()
                        ),
                        displayName
                    )
                }
                participantList
            }
            _participants.value = result.map { it.second.first }
            _participantDisplayNames.value = result.associate { it.first to it.second.second }
        }
    }

    fun sendMessage(threadId: Long, senderId: String, recipientId: String, text: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val threadDocId = threadDocIdByLocalId[threadId] ?: return@withContext
                val now = System.currentTimeMillis()
                val threadRef = firestore.collection(FirestoreCollections.CHAT_THREADS).document(threadDocId)
                Tasks.await(
                    threadRef.collection(FirestoreCollections.MESSAGES)
                        .add(
                            mapOf(
                                FirestoreFields.SENDER_ID to senderId,
                                FirestoreFields.RECIPIENT_ID to recipientId,
                                FirestoreFields.TEXT to text,
                                FirestoreFields.TYPE to ChatMessageTypes.TEXT,
                                FirestoreFields.MEDIA_URL to null,
                                FirestoreFields.THUMBNAIL_URL to null,
                                "durationMs" to null,
                                FirestoreFields.CREATED_AT to now,
                                FirestoreFields.READ_AT to null
                            )
                        )
                )
                val snapshot = Tasks.await(threadRef.get())
                val participantIds = (snapshot.get(FirestoreFields.PARTICIPANT_IDS) as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
                val unreadCounts = ((snapshot.get(FirestoreFields.UNREAD_COUNTS) as? Map<*, *>) ?: emptyMap<Any, Any>())
                    .mapNotNull { (k, v) -> (k as? String)?.let { key -> key to ((v as? Number)?.toInt() ?: 0) } }
                    .toMap()
                    .toMutableMap()
                participantIds.filter { it != senderId }.forEach { id ->
                    unreadCounts[id] = (unreadCounts[id] ?: 0) + 1
                }
                Tasks.await(
                    threadRef.set(
                        mapOf(
                            FirestoreFields.UPDATED_AT to now,
                            FirestoreFields.LAST_MESSAGE_TYPE to ChatMessageTypes.TEXT,
                            FirestoreFields.LAST_MESSAGE_PREVIEW to text.take(80),
                            FirestoreFields.UNREAD_COUNTS to unreadCounts
                        ),
                        SetOptions.merge()
                    )
                )
            }
            loadMessagesForThread(threadId)
        }
    }

    fun sendMessage(threadId: Long, senderId: String, text: String) {
        viewModelScope.launch {
            val recipientId = withContext(Dispatchers.IO) {
                val threadDocId = threadDocIdByLocalId[threadId] ?: return@withContext ""
                val snapshot = Tasks.await(firestore.collection(FirestoreCollections.CHAT_THREADS).document(threadDocId).get())
                val participantIds = (snapshot.get(FirestoreFields.PARTICIPANT_IDS) as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
                participantIds.firstOrNull { it != senderId } ?: ""
            }
            sendMessage(threadId, senderId, recipientId, text)
        }
    }

    fun sendMediaMessage(
        threadId: Long,
        senderId: String,
        localUri: Uri,
        mediaType: String,
        caption: String = "",
        onResult: (Boolean) -> Unit = {}
    ) {
        viewModelScope.launch {
            val success = withContext(Dispatchers.IO) {
                runCatching {
                    val normalizedMediaType = normalizeMediaType(mediaType)
                    val threadDocId = resolveThreadDocId(threadId) ?: return@runCatching false
                    val now = System.currentTimeMillis()
                    val messageRef = firestore.collection(FirestoreCollections.CHAT_THREADS)
                        .document(threadDocId)
                        .collection(FirestoreCollections.MESSAGES)
                        .document()
                    val extension = if (normalizedMediaType == "video") "mp4" else "jpg"
                    val storagePath = "chat_media/$threadDocId/${messageRef.id}/media.$extension"
                    val storageRef = storage.reference.child(storagePath)
                    Tasks.await(storageRef.putFile(localUri))
                    val mediaUrl = Tasks.await(storageRef.downloadUrl).toString()

                    val snapshot = Tasks.await(firestore.collection(FirestoreCollections.CHAT_THREADS).document(threadDocId).get())
                    val participantIds = (snapshot.get(FirestoreFields.PARTICIPANT_IDS) as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
                    val recipientId = participantIds.firstOrNull { it != senderId }.orEmpty()
                    val unreadCounts = ((snapshot.get(FirestoreFields.UNREAD_COUNTS) as? Map<*, *>) ?: emptyMap<Any, Any>())
                        .mapNotNull { (k, v) -> (k as? String)?.let { key -> key to ((v as? Number)?.toInt() ?: 0) } }
                        .toMap()
                        .toMutableMap()
                    participantIds.filter { it != senderId }.forEach { id ->
                        unreadCounts[id] = (unreadCounts[id] ?: 0) + 1
                    }

                    // Primary write: thread-scoped chat message.
                    Tasks.await(
                        messageRef.set(
                            mapOf(
                                FirestoreFields.SENDER_ID to senderId,
                                FirestoreFields.RECIPIENT_ID to recipientId,
                                FirestoreFields.TEXT to caption,
                                FirestoreFields.TYPE to normalizedMediaType,
                                FirestoreFields.MEDIA_URL to mediaUrl,
                                "storagePath" to storagePath,
                                FirestoreFields.THUMBNAIL_URL to null,
                                "durationMs" to null,
                                FirestoreFields.CREATED_AT to now,
                                FirestoreFields.READ_AT to null
                            )
                        )
                    )
                    // Mirror write: backend collection for easier validation/reporting.
                    Tasks.await(
                        firestore.collection(FirestoreCollections.CHAT_MEDIA_MESSAGES)
                            .document(messageRef.id)
                            .set(
                                mapOf(
                                    "threadDocId" to threadDocId,
                                    "threadLocalId" to threadId,
                                    FirestoreFields.SENDER_ID to senderId,
                                    FirestoreFields.RECIPIENT_ID to recipientId,
                                    FirestoreFields.PARTICIPANT_IDS to participantIds,
                                    FirestoreFields.TYPE to normalizedMediaType,
                                    "caption" to caption,
                                    FirestoreFields.MEDIA_URL to mediaUrl,
                                    "storagePath" to storagePath,
                                    FirestoreFields.CREATED_AT to now
                                )
                            )
                    )
                    Tasks.await(
                        firestore.collection(FirestoreCollections.CHAT_THREADS).document(threadDocId).set(
                            mapOf(
                                FirestoreFields.UPDATED_AT to now,
                                FirestoreFields.LAST_MESSAGE_TYPE to normalizedMediaType,
                                FirestoreFields.LAST_MESSAGE_PREVIEW to if (normalizedMediaType == ChatMessageTypes.VIDEO) {
                                    ChatMediaPreviewLabels.VIDEO
                                } else {
                                    ChatMediaPreviewLabels.PHOTO
                                },
                                FirestoreFields.UNREAD_COUNTS to unreadCounts
                            ),
                            SetOptions.merge()
                        )
                    )
                    true
                }.getOrDefault(false)
            }
            if (success) {
                loadMessagesForThread(threadId)
            }
            onResult(success)
        }
    }

    fun deleteMessage(message: ChatMessage) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val threadDocId = threadDocIdByLocalId[message.threadId] ?: return@withContext
                val matchingMessageQuerySnapshot = Tasks.await(
                    firestore.collection(FirestoreCollections.CHAT_THREADS)
                        .document(threadDocId)
                        .collection(FirestoreCollections.MESSAGES)
                        .whereEqualTo(FirestoreFields.SENDER_ID, message.senderId)
                        .whereEqualTo(FirestoreFields.TEXT, message.text)
                        .whereEqualTo(FirestoreFields.CREATED_AT, message.createdAt)
                        .get()
                )
                matchingMessageQuerySnapshot.documents.forEach { matchingMessageDocument ->
                    Tasks.await(matchingMessageDocument.reference.delete())
                }
            }
            _messages.value = _messages.value.filter { it.id != message.id }
        }
    }

    fun deleteThread(threadId: Long, currentUserId: String? = null) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val threadDocId = threadDocIdByLocalId[threadId] ?: return@withContext
                Tasks.await(
                    firestore.collection(FirestoreCollections.CHAT_THREADS)
                        .document(threadDocId)
                        .delete()
                )
            }
            if (_selectedThreadId.value == threadId) clearSelection()
            currentUserId?.let { loadThreads(it) }
        }
    }

    fun addParticipantToThread(threadId: Long, userId: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val threadDocId = threadDocIdByLocalId[threadId] ?: return@withContext
                val now = System.currentTimeMillis()
                val snapshot = Tasks.await(firestore.collection(FirestoreCollections.CHAT_THREADS).document(threadDocId).get())
                val participantIds = (snapshot.get(FirestoreFields.PARTICIPANT_IDS) as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
                if (!participantIds.contains(userId)) {
                    val updated = participantIds + userId
                    Tasks.await(
                        firestore.collection(FirestoreCollections.CHAT_THREADS)
                            .document(threadDocId)
                            .update(
                                mapOf(
                                    FirestoreFields.PARTICIPANT_IDS to updated,
                                    FirestoreFields.UPDATED_AT to now
                                )
                            )
                    )
                }
            }
            if (_selectedThreadId.value == threadId) loadParticipantsForThread(threadId)
        }
    }

    fun removeParticipantFromThread(threadId: Long, userId: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val threadDocId = threadDocIdByLocalId[threadId] ?: return@withContext
                val now = System.currentTimeMillis()
                val snapshot = Tasks.await(firestore.collection(FirestoreCollections.CHAT_THREADS).document(threadDocId).get())
                val participantIds = (snapshot.get(FirestoreFields.PARTICIPANT_IDS) as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
                if (participantIds.contains(userId)) {
                    val updated = participantIds.filter { it != userId }
                    Tasks.await(
                        firestore.collection(FirestoreCollections.CHAT_THREADS)
                            .document(threadDocId)
                            .update(
                                mapOf(
                                    FirestoreFields.PARTICIPANT_IDS to updated,
                                    FirestoreFields.UPDATED_AT to now
                                )
                            )
                    )
                }
            }
            if (_selectedThreadId.value == threadId) {
                loadParticipantsForThread(threadId)
                _currentThread.value = _currentThread.value
            }
        }
    }

    fun getThreadById(threadId: Long, onResult: (ChatThread?) -> Unit) {
        viewModelScope.launch {
            val thread = withContext(Dispatchers.IO) {
                val threadDocId = threadDocIdByLocalId[threadId] ?: return@withContext null
                val snapshot = Tasks.await(firestore.collection(FirestoreCollections.CHAT_THREADS).document(threadDocId).get())
                if (!snapshot.exists()) null
                else ChatThread(
                    id = threadId,
                    createdAt = snapshot.getLong(FirestoreFields.CREATED_AT) ?: System.currentTimeMillis(),
                    updatedAt = snapshot.getLong(FirestoreFields.UPDATED_AT)
                )
            }
            onResult(thread)
        }
    }

    fun getParticipantsForThread(threadId: Long, onResult: (List<ChatParticipant>) -> Unit) {
        viewModelScope.launch {
            val list = withContext(Dispatchers.IO) { _participants.value }
            onResult(list)
        }
    }

    private fun stableLongFromId(rawId: String): Long {
        return rawId.hashCode().toLong() and 0x7fffffff
    }

    private fun normalizeMediaType(raw: String): String {
        return when (raw.lowercase()) {
            "image", "photo", "jpg", "jpeg", "png" -> "image"
            "video", "mp4", "mov" -> "video"
            else -> "image"
        }
    }

    private suspend fun resolveThreadDocId(threadId: Long): String? {
        threadDocIdByLocalId[threadId]?.let { return it }
        val matchingThreadDocument = runCatching {
            Tasks.await(firestore.collection(FirestoreCollections.CHAT_THREADS).get(Source.SERVER))
                .documents
                .firstOrNull { stableLongFromId(it.id) == threadId }
        }.getOrNull()
        val threadDocumentId = matchingThreadDocument?.id
        if (threadDocumentId != null) {
            threadDocIdByLocalId[threadId] = threadDocumentId
        }
        return threadDocumentId
    }

    private suspend fun fetchAndCacheUserById(userId: String): User? {
        userMemoryCache[userId]?.let { return it }

        val firebaseDoc = runCatching {
            Tasks.await(firestore.collection(FirestoreCollections.USERS).document(userId).get())
        }.getOrNull()
        val resolvedDoc = if (firebaseDoc?.exists() == true) {
            firebaseDoc
        } else {
            runCatching {
                Tasks.await(
                    firestore.collection(FirestoreCollections.USERS)
                        .whereEqualTo(FirestoreFields.LOCAL_USER_ID, userId)
                        .limit(1)
                        .get()
                ).documents.firstOrNull()
            }.getOrNull()
        } ?: return null

        if (!resolvedDoc.exists()) return null
        val mapped = User(
            id = resolvedDoc.getString(FirestoreFields.LOCAL_USER_ID) ?: userId,
            email = resolvedDoc.getString(FirestoreFields.EMAIL) ?: return null,
            passwordHash = "firebase_auth",
            displayName = resolvedDoc.getString(FirestoreFields.DISPLAY_NAME),
            bio = resolvedDoc.getString(FirestoreFields.BIO),
            avatarUrl = resolvedDoc.getString(FirestoreFields.AVATAR_URL),
            isPrivate = resolvedDoc.getBoolean(FirestoreFields.IS_PRIVATE) ?: true,
            userType = AuthDefaults.STANDARD_USER_TYPE,
            createdAt = resolvedDoc.getLong(FirestoreFields.CREATED_AT) ?: System.currentTimeMillis(),
            updatedAt = resolvedDoc.getLong(FirestoreFields.UPDATED_AT)
        )
        cacheUser(mapped)
        return mapped
    }

    private suspend fun loadUserDirectory(forceRefresh: Boolean): List<User> {
        val now = System.currentTimeMillis()
        if (!forceRefresh && userDirectoryCache.isNotEmpty() && now - userDirectoryCacheAtMs < USER_DIRECTORY_CACHE_TTL_MS) {
            return userDirectoryCache
        }
        val userDirectoryDocuments = runCatching {
            Tasks.await(firestore.collection(FirestoreCollections.USERS).get(Source.SERVER)).documents
        }.getOrDefault(emptyList())
        val mapped = userDirectoryDocuments.mapNotNull { userDirectoryDocument ->
            val firebaseUid = userDirectoryDocument.id
            val userIdString = userDirectoryDocument.getString(FirestoreFields.LOCAL_USER_ID) ?: firebaseUid
            val email = userDirectoryDocument.getString(FirestoreFields.EMAIL) ?: return@mapNotNull null
            val user = User(
                id = userIdString,
                email = email,
                passwordHash = "firebase_auth",
                displayName = userDirectoryDocument.getString(FirestoreFields.DISPLAY_NAME),
                bio = userDirectoryDocument.getString(FirestoreFields.BIO),
                avatarUrl = userDirectoryDocument.getString(FirestoreFields.AVATAR_URL),
                isPrivate = userDirectoryDocument.getBoolean(FirestoreFields.IS_PRIVATE) ?: true,
                userType = AuthDefaults.STANDARD_USER_TYPE,
                createdAt = userDirectoryDocument.getLong(FirestoreFields.CREATED_AT) ?: System.currentTimeMillis(),
                updatedAt = userDirectoryDocument.getLong(FirestoreFields.UPDATED_AT)
            )
            userMemoryCache[user.id] = user
            userMemoryCache[firebaseUid] = user
            user
        }
        if (mapped.isNotEmpty()) {
            userDirectoryCache = mapped
            userDirectoryCacheAtMs = now
        }
        return mapped
    }

    private suspend fun markThreadAsReadAndOpened(threadId: Long, currentUserId: String) {
        if (currentUserId.isBlank()) return
        val threadDocId = threadDocIdByLocalId[threadId] ?: return
        val threadRef = firestore.collection(FirestoreCollections.CHAT_THREADS).document(threadDocId)
        runCatching {
            val selfIds = resolveUserIdentityCandidates(currentUserId)
            val snapshot = Tasks.await(threadRef.get())
            val unreadCounts = ((snapshot.get(FirestoreFields.UNREAD_COUNTS) as? Map<*, *>) ?: emptyMap<Any, Any>())
                .mapNotNull { (k, v) -> (k as? String)?.let { key -> key to ((v as? Number)?.toInt() ?: 0) } }
                .toMap()
                .toMutableMap()
            selfIds.forEach { selfId ->
                unreadCounts[selfId] = 0
            }
            val newThreadFor = ((snapshot.get(FirestoreFields.NEW_THREAD_FOR) as? List<*>) ?: emptyList<Any>())
                .mapNotNull { it as? String }
                .filterNot { selfIds.contains(it) }
            Tasks.await(
                threadRef.set(
                    mapOf(
                        FirestoreFields.UNREAD_COUNTS to unreadCounts,
                        FirestoreFields.NEW_THREAD_FOR to newThreadFor
                    ),
                    SetOptions.merge()
                )
            )
            val unreadMessages = Tasks.await(
                threadRef.collection(FirestoreCollections.MESSAGES)
                    .whereEqualTo(FirestoreFields.READ_AT, null)
                    .get()
            )
            val now = System.currentTimeMillis()
            val batch = firestore.batch()
            unreadMessages.documents
                .filterNot { selfIds.contains(it.getString(FirestoreFields.SENDER_ID).orEmpty()) }
                .forEach { unreadMessageDocument -> batch.update(unreadMessageDocument.reference, FirestoreFields.READ_AT, now) }
            if (!unreadMessages.isEmpty) {
                Tasks.await(batch.commit())
            }
        }
    }

    private fun updateThreadUnreadStateLocally(threadId: Long, currentUserId: String) {
        _threads.value = _threads.value.map { item ->
            if (item.thread.id != threadId) {
                item
            } else {
                item.copy(unreadCount = 0, isNewForCurrentUser = false)
            }
        }
    }

    private fun resolveUnreadCountForUser(unreadCounts: Map<String, Int>, selfIds: Set<String>): Int {
        if (selfIds.isEmpty()) return 0
        return selfIds.maxOfOrNull { selfId -> unreadCounts[selfId] ?: 0 } ?: 0
    }

    private fun containsAnyIdentity(values: List<String>, selfIds: Set<String>): Boolean {
        return values.any { value -> selfIds.contains(value) }
    }

    private suspend fun resolveUserIdentityCandidates(userId: String): Set<String> {
        val ids = mutableSetOf(userId)
        val directDoc = runCatching {
            Tasks.await(firestore.collection(FirestoreCollections.USERS).document(userId).get(Source.SERVER))
        }.getOrNull()
        val localFromDirect = directDoc?.getString(FirestoreFields.LOCAL_USER_ID)
        if (!localFromDirect.isNullOrBlank()) ids += localFromDirect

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
        return fetchAndCacheUserById(userId)?.id
    }

    private suspend fun loadApprovedFriendIds(currentUserId: String): Set<String> {
        val selfIds = resolveUserIdentityCandidates(currentUserId)
        val friendshipRuleIds = selfIds.flatMap { identity ->
            runCatching {
                Tasks.await(
                    firestore.collection(FirestoreCollections.FRIENDSHIPS)
                        .whereEqualTo(FirestoreFields.USER_ID, identity)
                        .get(Source.SERVER)
                ).documents.mapNotNull { it.getString(FirestoreFields.FRIEND_ID) }
            }.getOrDefault(emptyList())
        } + selfIds.flatMap { identity ->
            runCatching {
                Tasks.await(
                    firestore.collection(FirestoreCollections.FRIENDSHIPS)
                        .whereEqualTo(FirestoreFields.FRIEND_ID, identity)
                        .get(Source.SERVER)
                ).documents.mapNotNull { it.getString(FirestoreFields.USER_ID) }
            }.getOrDefault(emptyList())
        }
        val acceptedRequestRuleIds = selfIds.flatMap { identity ->
            runCatching {
                Tasks.await(
                    firestore.collection(FirestoreCollections.FRIEND_REQUESTS)
                        .whereEqualTo(FirestoreFields.FROM_USER_ID, identity)
                        .whereEqualTo(FirestoreFields.ACCEPTED, true)
                        .get(Source.SERVER)
                ).documents.mapNotNull { it.getString(FirestoreFields.TO_USER_ID) }
            }.getOrDefault(emptyList())
        } + selfIds.flatMap { identity ->
            runCatching {
                Tasks.await(
                    firestore.collection(FirestoreCollections.FRIEND_REQUESTS)
                        .whereEqualTo(FirestoreFields.TO_USER_ID, identity)
                        .whereEqualTo(FirestoreFields.ACCEPTED, true)
                        .get(Source.SERVER)
                ).documents.mapNotNull { it.getString(FirestoreFields.FROM_USER_ID) }
            }.getOrDefault(emptyList())
        }
        return (friendshipRuleIds + acceptedRequestRuleIds)
            .distinct()
            .mapNotNull { resolveCanonicalLocalUserId(it) }
            .toSet()
    }

    private suspend fun resolveOutgoingPendingRequestLocalIds(currentUserId: String): Set<String> {
        val selfIds = resolveUserIdentityCandidates(currentUserId)
        val targetIds = selfIds.flatMap { identity ->
            runCatching {
                Tasks.await(
                    firestore.collection(FirestoreCollections.FRIEND_REQUESTS)
                        .whereEqualTo(FirestoreFields.FROM_USER_ID, identity)
                        .whereEqualTo(FirestoreFields.ACCEPTED, false)
                        .get(Source.SERVER)
                ).documents.mapNotNull { it.getString(FirestoreFields.TO_USER_ID) }
            }.getOrDefault(emptyList())
        }.distinct()
        return targetIds.mapNotNull { resolveCanonicalLocalUserId(it) }.toSet()
    }

    private suspend fun canStartDirectChat(currentUserId: String, targetUserId: String): Boolean {
        val targetUser = fetchAndCacheUserById(targetUserId) ?: return false
        return !targetUser.isPrivate || loadApprovedFriendIds(currentUserId).contains(targetUser.id)
    }

    private suspend fun cacheUser(user: User) {
        userMemoryCache[user.id] = user
        val firebaseUidDoc = runCatching {
            Tasks.await(
                firestore.collection(FirestoreCollections.USERS)
                    .whereEqualTo(FirestoreFields.LOCAL_USER_ID, user.id)
                    .limit(1)
                    .get(Source.SERVER)
            ).documents.firstOrNull()
        }.getOrNull()
        if (firebaseUidDoc != null) {
            userMemoryCache[firebaseUidDoc.id] = user
        }
    }

    private data class SearchUsersResult(
        val users: List<User>,
        val status: String?
    )

    private sealed interface CreateThreadResult {
        data class Success(val localThreadId: Long) : CreateThreadResult
        data class Error(val message: String) : CreateThreadResult
        data object NotAllowed : CreateThreadResult
    }

    private fun toFriendlyFirestoreError(error: Throwable): String {
        val firestoreError = error as? FirebaseFirestoreException
        return when (firestoreError?.code) {
            FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                "Permission denied by Firestore rules."
            FirebaseFirestoreException.Code.UNAVAILABLE ->
                "Network unavailable. Please try again."
            FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ->
                "Request timed out. Please try again."
            else -> {
                val details = error.message?.takeIf { it.isNotBlank() }
                    ?: ChatSearchStatusMessages.UNKNOWN_ERROR
                "Action failed: $details"
            }
        }
    }
}

class ChatViewModelFactory(private val application: Application) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (application !is NightlifeApplication) {
            throw IllegalArgumentException("Application must be NightlifeApplication")
        }
        return ChatViewModel(
            FirebaseFirestore.getInstance(),
            FirebaseStorage.getInstance()
        ) as T
    }
}
