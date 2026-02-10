package com.yourapp.repository

import com.yourapp.dao.ChatParticipantDao
import com.yourapp.model.ChatParticipant

class ChatParticipantRepository(private val chatParticipantDao: ChatParticipantDao) {
    suspend fun getById(id: Long): ChatParticipant? = chatParticipantDao.getById(id)
    suspend fun getAll(): List<ChatParticipant> = chatParticipantDao.getAll()
    suspend fun getByThreadId(threadId: Long): List<ChatParticipant> = chatParticipantDao.getByThreadId(threadId)
    suspend fun getByUserId(userId: String): List<ChatParticipant> = chatParticipantDao.getByUserId(userId)
    suspend fun add(chatParticipant: ChatParticipant) { chatParticipantDao.insert(chatParticipant) }
    suspend fun update(chatParticipant: ChatParticipant) { chatParticipantDao.update(chatParticipant) }
    suspend fun delete(chatParticipant: ChatParticipant) { chatParticipantDao.delete(chatParticipant) }
}
