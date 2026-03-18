package com.yourapp.repository

import com.yourapp.dao.TicketListingDao
import com.yourapp.model.TicketListing

class TicketListingRepository(private val ticketListingDao: TicketListingDao) {
    suspend fun getById(id: Long): TicketListing? = ticketListingDao.getById(id)
    suspend fun getAll(): List<TicketListing> = ticketListingDao.getAll()
    suspend fun getBySellerId(sellerId: String): List<TicketListing> = ticketListingDao.getBySellerId(sellerId)
    suspend fun add(ticketListing: TicketListing) { ticketListingDao.insert(ticketListing) }
    suspend fun update(ticketListing: TicketListing) { ticketListingDao.update(ticketListing) }
    suspend fun delete(ticketListing: TicketListing) { ticketListingDao.delete(ticketListing) }
    suspend fun deleteAll() { ticketListingDao.deleteAll() }
}
