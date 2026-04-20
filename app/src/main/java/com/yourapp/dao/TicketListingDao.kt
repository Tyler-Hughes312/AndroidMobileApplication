package com.yourapp.dao

import androidx.room.*
import com.yourapp.model.TicketListing

@Dao
interface TicketListingDao {
    @Query("SELECT * FROM ticket_listings WHERE id = :id")
    suspend fun getById(id: Long): TicketListing?

    @Query("SELECT * FROM ticket_listings")
    suspend fun getAll(): List<TicketListing>

    @Query("SELECT * FROM ticket_listings WHERE verificationStatus = :status ORDER BY createdAt DESC")
    suspend fun getByVerificationStatus(status: String): List<TicketListing>

    @Query("SELECT * FROM ticket_listings WHERE sellerId = :sellerId")
    suspend fun getBySellerId(sellerId: String): List<TicketListing>

    @Query("SELECT * FROM ticket_listings WHERE buyerUserId = :buyerUserId ORDER BY createdAt DESC")
    suspend fun getByBuyerUserId(buyerUserId: String): List<TicketListing>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(ticketListing: TicketListing)

    @Update
    suspend fun update(ticketListing: TicketListing)

    @Delete
    suspend fun delete(ticketListing: TicketListing)

    @Query("DELETE FROM ticket_listings")
    suspend fun deleteAll(): Int
}
