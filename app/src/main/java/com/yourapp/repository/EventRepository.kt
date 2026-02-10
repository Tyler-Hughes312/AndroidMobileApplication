package com.yourapp.repository

import com.yourapp.dao.EventDao
import com.yourapp.model.Event

class EventRepository(private val eventDao: EventDao) {
    suspend fun getById(id: Long): Event? = eventDao.getById(id)
    suspend fun getAll(): List<Event> = eventDao.getAll()
    suspend fun getByVenueId(venueId: String): List<Event> = eventDao.getByVenueId(venueId)
    suspend fun add(event: Event) { eventDao.insert(event) }
    suspend fun update(event: Event) { eventDao.update(event) }
    suspend fun delete(event: Event) { eventDao.delete(event) }
}
