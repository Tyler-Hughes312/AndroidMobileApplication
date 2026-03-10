package com.yourapp.viewmodel

// -------- AI usage (prompts) --------
// Prompt: "build out the chatviewmodel using all 3 chat models" / "backend and MVVM for the chats is built out"
//         → Full ChatViewModel with ChatThreadRepository, ChatParticipantRepository, ChatMessageRepository, UserRepository;
//         loadThreads, createThread, selectThread, messages/participants/threads StateFlows, sendMessage, deleteMessage,
//         deleteThread, addParticipantToThread, removeParticipantFromThread; ChatThreadWithOther; ChatViewModelFactory.
// Prompt: "+ button new chat; allow group chats" → createGroupThread(creatorId, participantIds); ChatThreadWithOther.otherParticipants for 1:1 and group list display.

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.yourapp.database.NightlifeApplication
import com.yourapp.model.ChatMessage
import com.yourapp.model.ChatParticipant
import com.yourapp.model.ChatThread
import com.yourapp.model.User
import com.yourapp.repository.ChatMessageRepository
import com.yourapp.repository.ChatParticipantRepository
import com.yourapp.repository.ChatThreadRepository
import com.yourapp.repository.UserRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** UI model: a thread plus the other participant(s) for list display. 1:1 = one user, group = multiple. */
data class ChatThreadWithOther(val thread: ChatThread, val otherParticipants: List<User>)

class ChatViewModel(
    private val chatThreadRepository: ChatThreadRepository,
    private val chatParticipantRepository: ChatParticipantRepository,
    private val chatMessageRepository: ChatMessageRepository,
    private val userRepository: UserRepository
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

    fun loadThreads(userId: String) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                chatParticipantRepository.getByUserId(userId).mapNotNull { cp ->
                    val thread = chatThreadRepository.getById(cp.threadId) ?: return@mapNotNull null
                    val otherParticipants = chatParticipantRepository.getByThreadId(cp.threadId)
                        .filter { it.userId != userId }
                        .mapNotNull { userRepository.getUserById(it.userId) }
                    ChatThreadWithOther(thread, otherParticipants)
                }
            }
            _threads.value = result
        }
    }

    fun createThread(userId1: String, userId2: String) {
        viewModelScope.launch {
            val threadId = withContext(Dispatchers.IO) {
                val now = System.currentTimeMillis()
                val thread = ChatThread(createdAt = now, updatedAt = now)
                val id = chatThreadRepository.add(thread)
                chatParticipantRepository.add(
                    ChatParticipant(threadId = id, userId = userId1, joinedAt = now)
                )
                chatParticipantRepository.add(
                    ChatParticipant(threadId = id, userId = userId2, joinedAt = now)
                )
                id
            }
            _lastCreatedThreadId.value = threadId
        }
    }

    /** Creates a group thread with creator + all participant ids. */
    fun createGroupThread(creatorId: String, participantIds: List<String>) {
        viewModelScope.launch {
            val threadId = withContext(Dispatchers.IO) {
                val now = System.currentTimeMillis()
                val thread = ChatThread(createdAt = now, updatedAt = now)
                val id = chatThreadRepository.add(thread)
                chatParticipantRepository.add(
                    ChatParticipant(threadId = id, userId = creatorId, joinedAt = now)
                )
                participantIds.forEach { uid ->
                    chatParticipantRepository.add(
                        ChatParticipant(threadId = id, userId = uid, joinedAt = now)
                    )
                }
                id
            }
            _lastCreatedThreadId.value = threadId
        }
    }

    fun clearLastCreatedThreadId() {
        _lastCreatedThreadId.value = null
    }

    fun selectThread(threadId: Long) {
        _selectedThreadId.value = threadId
        viewModelScope.launch {
            val thread = withContext(Dispatchers.IO) { chatThreadRepository.getById(threadId) }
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
                chatMessageRepository.getByThreadId(threadId)
            }
            _messages.value = list
        }
    }

    fun loadParticipantsForThread(threadId: Long) {
        viewModelScope.launch {
            val list = withContext(Dispatchers.IO) {
                chatParticipantRepository.getByThreadId(threadId)
            }
            _participants.value = list
        }
    }

    fun sendMessage(threadId: Long, senderId: String, recipientId: String, text: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val message = ChatMessage(
                    threadId = threadId,
                    senderId = senderId,
                    recipientId = recipientId,
                    text = text,
                    createdAt = System.currentTimeMillis(),
                    readAt = null
                )
                chatMessageRepository.add(message)
            }
            loadMessagesForThread(threadId)
        }
    }

    fun sendMessage(threadId: Long, senderId: String, text: String) {
        viewModelScope.launch {
            val recipientId = withContext(Dispatchers.IO) {
                chatParticipantRepository.getByThreadId(threadId)
                    .firstOrNull { it.userId != senderId }?.userId ?: ""
            }
            sendMessage(threadId, senderId, recipientId, text)
        }
    }

    fun deleteMessage(message: ChatMessage) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                chatMessageRepository.delete(message)
            }
            _messages.value = _messages.value.filter { it.id != message.id }
        }
    }

    fun deleteThread(threadId: Long, currentUserId: String? = null) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                chatThreadRepository.deleteById(threadId)
            }
            if (_selectedThreadId.value == threadId) clearSelection()
            currentUserId?.let { loadThreads(it) }
        }
    }

    fun addParticipantToThread(threadId: Long, userId: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val now = System.currentTimeMillis()
                chatParticipantRepository.add(
                    ChatParticipant(threadId = threadId, userId = userId, joinedAt = now)
                )
                chatThreadRepository.getById(threadId)?.let { thread ->
                    chatThreadRepository.update(thread.copy(updatedAt = now))
                }
            }
            if (_selectedThreadId.value == threadId) loadParticipantsForThread(threadId)
        }
    }

    fun removeParticipantFromThread(threadId: Long, userId: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val participant = chatParticipantRepository.getByThreadId(threadId)
                    .firstOrNull { it.userId == userId }
                if (participant != null) {
                    chatParticipantRepository.delete(participant)
                    val now = System.currentTimeMillis()
                    chatThreadRepository.getById(threadId)?.let { thread ->
                        chatThreadRepository.update(thread.copy(updatedAt = now))
                    }
                }
            }
            if (_selectedThreadId.value == threadId) {
                loadParticipantsForThread(threadId)
                _currentThread.value = withContext(Dispatchers.IO) {
                    chatThreadRepository.getById(threadId)
                }
            }
        }
    }

    fun getThreadById(threadId: Long, onResult: (ChatThread?) -> Unit) {
        viewModelScope.launch {
            val thread = withContext(Dispatchers.IO) { chatThreadRepository.getById(threadId) }
            onResult(thread)
        }
    }

    fun getParticipantsForThread(threadId: Long, onResult: (List<ChatParticipant>) -> Unit) {
        viewModelScope.launch {
            val list = withContext(Dispatchers.IO) {
                chatParticipantRepository.getByThreadId(threadId)
            }
            onResult(list)
        }
    }
}

class ChatViewModelFactory(private val application: Application) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        val app = application as? NightlifeApplication
            ?: throw IllegalArgumentException("Application must be NightlifeApplication")
        return ChatViewModel(
            app.chatThreadRepository,
            app.chatParticipantRepository,
            app.chatMessageRepository,
            app.userRepository
        ) as T
    }
}
