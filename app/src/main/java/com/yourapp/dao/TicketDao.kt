package com.yourapp.dao

import androidx.room.*
import com.yourapp.model.Ticket

@Dao
interface TicketDao {
    @Query("SELECT * FROM tickets WHERE id = :id")
    suspend fun getById(id: Long): Ticket?

    @Query("SELECT * FROM tickets")
    suspend fun getAll(): List<Ticket>

    @Query("SELECT * FROM tickets WHERE userId = :userId")
    suspend fun getByUserId(userId: String): List<Ticket>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(ticket: Ticket)

    @Update
    suspend fun update(ticket: Ticket)

    @Delete
    suspend fun delete(ticket: Ticket)

    @Query("DELETE FROM tickets")
    suspend fun deleteAll(): Int
}
