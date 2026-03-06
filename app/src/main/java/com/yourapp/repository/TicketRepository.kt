package com.yourapp.repository

import com.yourapp.dao.TicketDao
import com.yourapp.model.Ticket

class TicketRepository(private val ticketDao: TicketDao) {
    suspend fun getById(id: Long): Ticket? = ticketDao.getById(id)
    suspend fun getAll(): List<Ticket> = ticketDao.getAll()
    suspend fun getByUserId(userId: String): List<Ticket> = ticketDao.getByUserId(userId)
    suspend fun add(ticket: Ticket) { ticketDao.insert(ticket) }
    suspend fun update(ticket: Ticket) { ticketDao.update(ticket) }
    suspend fun delete(ticket: Ticket) { ticketDao.delete(ticket) }
    suspend fun deleteAll() { ticketDao.deleteAll() }
}
