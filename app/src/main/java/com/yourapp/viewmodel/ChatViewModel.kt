package com.yourapp.viewmodel

// -------- AI usage (prompts) --------
// Prompt: "build out the chatviewmodel using all 3 chat models" / "backend and MVVM for the chats is built out"
//         → Full ChatViewModel with ChatThreadRepository, ChatParticipantRepository, ChatMessageRepository, UserRepository;
//         loadThreads, createThread, selectThread, messages/participants/threads StateFlows, sendMessage, deleteMessage,
//         deleteThread, addParticipantToThread, removeParticipantFromThread; ChatThreadWithOther; ChatViewModelFactory.
// Prompt: "+ button new chat; allow group chats" → createGroupThread(creatorId, participantIds); ChatThreadWithOther.otherParticipants for 1:1 and group list display.

import android.app.Application
import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.yourapp.database.NightlifeApplication
import com.yourapp.model.ChatMessage
import com.yourapp.model.ChatParticipant
import com.yourapp.model.ChatThread
import com.yourapp.model.User
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** UI model: a thread plus the other participant(s) for list display. 1:1 = one user, group = multiple. */
data class ChatThreadWithOther(val thread: ChatThread, val otherParticipants: List<User>)

class ChatViewModel(
    private val firestore: FirebaseFirestore
) : ViewModel() {

    private val _threads = MutableStateFlow<List<ChatThreadWithOther>>(emptyList())
    val threads: StateFlow<List<ChatThreadWithOther>> = _threads.asStateFlow()

    private val _currentThread = MutableStateFlow<ChatThread?>(null)
    val currentThread: StateFlow<ChatThread?> = _currentThread.asStateFlow()

    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _participants = MutableStateFlow<List<ChatParticipant>>(emptyList())
    val participants: StateFlow<List<ChatParticipant>> = _participants.asStateFlow()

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

    private val threadDocIdByLocalId = mutableMapOf<Long, String>()
    private var currentSelectedThreadDocId: String? = null
    private val userMemoryCache = mutableMapOf<String, User>()

    fun loadThreads(userId: String) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                val selfIds = resolveUserIdentityCandidates(userId)
                val snapshots = selfIds.flatMap { identity ->
                    runCatching {
                        Tasks.await(
                            firestore.collection("chat_threads")
                                .whereArrayContains("participantIds", identity)
                                .get()
                        ).documents
                    }.getOrDefault(emptyList())
                }.distinctBy { it.id }

                snapshots.mapNotNull { doc ->
                    val participantIds = (doc.get("participantIds") as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
                    val createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis()
                    val updatedAt = doc.getLong("updatedAt")
                    val localThreadId = stableLongFromId(doc.id)
                    threadDocIdByLocalId[localThreadId] = doc.id

                    val otherParticipants = participantIds
                        .filter { !selfIds.contains(it) }
                        .mapNotNull { participantId ->
                            val user = fetchAndCacheUserById(participantId)
                            user
                        }

                    ChatThreadWithOther(
                        thread = ChatThread(id = localThreadId, createdAt = createdAt, updatedAt = updatedAt),
                        otherParticipants = otherParticipants
                    )
                }
            }
            _threads.value = result
            loadFriendIds(userId)
        }
    }

    fun createThread(userId1: String, userId2: String) {
        viewModelScope.launch {
            val localId = withContext(Dispatchers.IO) {
                val now = System.currentTimeMillis()
                val user1Ids = resolveUserIdentityCandidates(userId1)
                val user2Ids = resolveUserIdentityCandidates(userId2)
                val existing = user1Ids.flatMap { identity ->
                    runCatching {
                        Tasks.await(
                            firestore.collection("chat_threads")
                                .whereArrayContains("participantIds", identity)
                                .get()
                        ).documents
                    }.getOrDefault(emptyList())
                }.distinctBy { it.id }.firstOrNull { doc ->
                    val participants = (doc.get("participantIds") as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
                    participants.size == 2 &&
                        participants.any { user1Ids.contains(it) } &&
                        participants.any { user2Ids.contains(it) }
                }

                val threadDocId = if (existing != null) {
                    existing.id
                } else {
                    val newDoc = firestore.collection("chat_threads").document()
                    Tasks.await(
                        newDoc.set(
                            mapOf(
                                "participantIds" to listOf(userId1, userId2),
                                "createdAt" to now,
                                "updatedAt" to now
                            )
                        )
                    )
                    newDoc.id
                }

                val localThreadId = stableLongFromId(threadDocId)
                threadDocIdByLocalId[localThreadId] = threadDocId
                localThreadId
            }
            addFriend(userId1, userId2)
            _lastCreatedThreadId.value = localId
            loadThreads(userId1)
        }
    }

    /** Creates a group thread with creator + all participant ids. */
    fun createGroupThread(creatorId: String, participantIds: List<String>) {
        viewModelScope.launch {
            val localId = withContext(Dispatchers.IO) {
                val now = System.currentTimeMillis()
                val allParticipants = (participantIds + creatorId).distinct()
                val newDoc = firestore.collection("chat_threads").document()
                Tasks.await(
                    newDoc.set(
                        mapOf(
                            "participantIds" to allParticipants,
                            "createdAt" to now,
                            "updatedAt" to now
                        )
                    )
                )
                allParticipants
                    .filter { it != creatorId }
                    .forEach { addFriend(creatorId, it) }
                val localThreadId = stableLongFromId(newDoc.id)
                threadDocIdByLocalId[localThreadId] = newDoc.id
                localThreadId
            }
            _lastCreatedThreadId.value = localId
            loadThreads(creatorId)
        }
    }

    fun searchUsers(currentUserId: String?, query: String) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                val normalizedQuery = query.trim().lowercase()
                val fetch = runCatching {
                    val snapshots = Tasks.await(
                        firestore.collection("users").get(Source.SERVER)
                    )
                    snapshots.documents.mapNotNull { doc ->
                        val firebaseUid = doc.id
                        val localIdString = doc.getString("localUserId")
                        val userIdString = localIdString ?: firebaseUid
                        if (!currentUserId.isNullOrBlank()) {
                            if (userIdString == currentUserId) return@mapNotNull null
                            if (firebaseUid == currentUserId) return@mapNotNull null
                        }
                        val email = doc.getString("email") ?: return@mapNotNull null
                        val displayName = doc.getString("displayName")
                        val bio = doc.getString("bio")
                        val avatarUrl = doc.getString("avatarUrl")
                        val user = User(
                            id = userIdString,
                            email = email,
                            passwordHash = "firebase_auth",
                            displayName = displayName,
                            bio = bio,
                            avatarUrl = avatarUrl,
                            isPrivate = false,
                            userType = "standard",
                            createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis(),
                            updatedAt = doc.getLong("updatedAt")
                        )
                        cacheUser(user)
                        user
                    }
                }
                if (fetch.isFailure) {
                    return@withContext SearchUsersResult(
                        users = emptyList(),
                        status = "Could not load users from Firebase server: ${fetch.exceptionOrNull()?.message ?: "unknown error"}"
                    )
                }
                val allServerUsers = fetch.getOrDefault(emptyList())
                val filtered = allServerUsers.filter { user ->
                    if (normalizedQuery.isBlank()) return@filter true
                    val name = (user.displayName ?: user.email).lowercase()
                    name.contains(normalizedQuery) || user.email.lowercase().contains(normalizedQuery)
                }
                val status = when {
                    allServerUsers.isEmpty() -> "No users exist in Firebase yet."
                    filtered.isEmpty() && allServerUsers.size == 1 -> "No other users yet. Create another account to test adding friends."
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
                resolveUserIdentityCandidates(currentUserId).flatMap { identity ->
                    runCatching {
                        Tasks.await(
                            firestore.collection("friendships")
                                .whereEqualTo("userId", identity)
                                .get()
                        ).documents.mapNotNull { it.getString("friendId") }
                    }.getOrDefault(emptyList())
                }.toSet()
            }
            _friendIds.value = ids
        }
    }

    fun addFriend(currentUserId: String, friendUserId: String) {
        if (currentUserId == friendUserId) return
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val now = System.currentTimeMillis()
                val forwardId = "${currentUserId}_$friendUserId"
                Tasks.await(
                    firestore.collection("friendships")
                        .document(forwardId)
                        .set(
                            mapOf(
                                "userId" to currentUserId,
                                "friendId" to friendUserId,
                                "createdAt" to now
                            )
                        )
                )
            }
            loadFriendIds(currentUserId)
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
                    val snapshot = Tasks.await(firestore.collection("chat_threads").document(docId).get())
                    if (!snapshot.exists()) return@let null
                    ChatThread(
                        id = threadId,
                        createdAt = snapshot.getLong("createdAt") ?: System.currentTimeMillis(),
                        updatedAt = snapshot.getLong("updatedAt")
                    )
                }
            }
            _currentThread.value = thread
            loadMessagesForThread(threadId)
            loadParticipantsForThread(threadId)
        }
    }

    fun clearSelection() {
        _selectedThreadId.value = null
        _currentThread.value = null
        _messages.value = emptyList()
        _participants.value = emptyList()
    }

    fun loadMessagesForThread(threadId: Long) {
        viewModelScope.launch {
            val list = withContext(Dispatchers.IO) {
                val threadDocId = threadDocIdByLocalId[threadId] ?: return@withContext emptyList()
                val docs = Tasks.await(
                    firestore.collection("chat_threads")
                        .document(threadDocId)
                        .collection("messages")
                        .orderBy("createdAt")
                        .get()
                )
                docs.documents.map { doc ->
                    ChatMessage(
                        id = stableLongFromId(doc.id),
                        threadId = threadId,
                        senderId = doc.getString("senderId").orEmpty(),
                        recipientId = doc.getString("recipientId").orEmpty(),
                        text = doc.getString("text").orEmpty(),
                        createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis(),
                        readAt = doc.getLong("readAt")
                    )
                }
            }
            _messages.value = list
        }
    }

    fun loadParticipantsForThread(threadId: Long) {
        viewModelScope.launch {
            val list = withContext(Dispatchers.IO) {
                val threadDocId = threadDocIdByLocalId[threadId] ?: return@withContext emptyList()
                val snapshot = Tasks.await(firestore.collection("chat_threads").document(threadDocId).get())
                val participantIds = (snapshot.get("participantIds") as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
                participantIds.mapIndexed { index, uid ->
                    fetchAndCacheUserById(uid)
                    ChatParticipant(
                        id = index.toLong(),
                        threadId = threadId,
                        userId = uid,
                        joinedAt = snapshot.getLong("createdAt") ?: System.currentTimeMillis()
                    )
                }
            }
            _participants.value = list
        }
    }

    fun sendMessage(threadId: Long, senderId: String, recipientId: String, text: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val threadDocId = threadDocIdByLocalId[threadId] ?: return@withContext
                val now = System.currentTimeMillis()
                Tasks.await(
                    firestore.collection("chat_threads")
                        .document(threadDocId)
                        .collection("messages")
                        .add(
                            mapOf(
                                "senderId" to senderId,
                                "recipientId" to recipientId,
                                "text" to text,
                                "createdAt" to now,
                                "readAt" to null
                            )
                        )
                )
                Tasks.await(
                    firestore.collection("chat_threads")
                        .document(threadDocId)
                        .update("updatedAt", now)
                )
            }
            loadMessagesForThread(threadId)
        }
    }

    fun sendMessage(threadId: Long, senderId: String, text: String) {
        viewModelScope.launch {
            val recipientId = withContext(Dispatchers.IO) {
                val threadDocId = threadDocIdByLocalId[threadId] ?: return@withContext ""
                val snapshot = Tasks.await(firestore.collection("chat_threads").document(threadDocId).get())
                val participantIds = (snapshot.get("participantIds") as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
                participantIds.firstOrNull { it != senderId } ?: ""
            }
            sendMessage(threadId, senderId, recipientId, text)
        }
    }

    fun deleteMessage(message: ChatMessage) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val threadDocId = threadDocIdByLocalId[message.threadId] ?: return@withContext
                val docs = Tasks.await(
                    firestore.collection("chat_threads")
                        .document(threadDocId)
                        .collection("messages")
                        .whereEqualTo("senderId", message.senderId)
                        .whereEqualTo("text", message.text)
                        .whereEqualTo("createdAt", message.createdAt)
                        .get()
                )
                docs.documents.forEach { doc ->
                    Tasks.await(doc.reference.delete())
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
                    firestore.collection("chat_threads")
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
                val snapshot = Tasks.await(firestore.collection("chat_threads").document(threadDocId).get())
                val participantIds = (snapshot.get("participantIds") as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
                if (!participantIds.contains(userId)) {
                    val updated = participantIds + userId
                    Tasks.await(
                        firestore.collection("chat_threads")
                            .document(threadDocId)
                            .update(
                                mapOf(
                                    "participantIds" to updated,
                                    "updatedAt" to now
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
                val snapshot = Tasks.await(firestore.collection("chat_threads").document(threadDocId).get())
                val participantIds = (snapshot.get("participantIds") as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
                if (participantIds.contains(userId)) {
                    val updated = participantIds.filter { it != userId }
                    Tasks.await(
                        firestore.collection("chat_threads")
                            .document(threadDocId)
                            .update(
                                mapOf(
                                    "participantIds" to updated,
                                    "updatedAt" to now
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
                val snapshot = Tasks.await(firestore.collection("chat_threads").document(threadDocId).get())
                if (!snapshot.exists()) null
                else ChatThread(
                    id = threadId,
                    createdAt = snapshot.getLong("createdAt") ?: System.currentTimeMillis(),
                    updatedAt = snapshot.getLong("updatedAt")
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

    private suspend fun fetchAndCacheUserById(userId: String): User? {
        userMemoryCache[userId]?.let { return it }

        val firebaseDoc = runCatching {
            Tasks.await(firestore.collection("users").document(userId).get())
        }.getOrNull()
        val resolvedDoc = if (firebaseDoc?.exists() == true) {
            firebaseDoc
        } else {
            runCatching {
                Tasks.await(
                    firestore.collection("users")
                        .whereEqualTo("localUserId", userId)
                        .limit(1)
                        .get()
                ).documents.firstOrNull()
            }.getOrNull()
        } ?: return null

        if (!resolvedDoc.exists()) return null
        val mapped = User(
            id = resolvedDoc.getString("localUserId") ?: userId,
            email = resolvedDoc.getString("email") ?: return null,
            passwordHash = "firebase_auth",
            displayName = resolvedDoc.getString("displayName"),
            bio = resolvedDoc.getString("bio"),
            avatarUrl = resolvedDoc.getString("avatarUrl"),
            isPrivate = false,
            userType = "standard",
            createdAt = resolvedDoc.getLong("createdAt") ?: System.currentTimeMillis(),
            updatedAt = resolvedDoc.getLong("updatedAt")
        )
        cacheUser(mapped)
        return mapped
    }

    private suspend fun resolveUserIdentityCandidates(userId: String): Set<String> {
        val ids = mutableSetOf(userId)
        val directDoc = runCatching {
            Tasks.await(firestore.collection("users").document(userId).get(Source.SERVER))
        }.getOrNull()
        val localFromDirect = directDoc?.getString("localUserId")
        if (!localFromDirect.isNullOrBlank()) ids += localFromDirect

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

    private suspend fun cacheUser(user: User) {
        userMemoryCache[user.id] = user
        val firebaseUidDoc = runCatching {
            Tasks.await(
                firestore.collection("users")
                    .whereEqualTo("localUserId", user.id)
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
}

class ChatViewModelFactory(private val application: Application) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (application !is NightlifeApplication) {
            throw IllegalArgumentException("Application must be NightlifeApplication")
        }
        return ChatViewModel(
            FirebaseFirestore.getInstance()
        ) as T
    }
}
