package com.yourapp.dao

import androidx.room.*
import com.yourapp.model.Report

@Dao
interface ReportDao {
    @Query("SELECT * FROM reports WHERE id = :id")
    suspend fun getById(id: Long): Report?

    @Query("SELECT * FROM reports")
    suspend fun getAll(): List<Report>

    @Query("SELECT * FROM reports WHERE reporterId = :reporterId")
    suspend fun getByReporterId(reporterId: String): List<Report>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(report: Report)

    @Update
    suspend fun update(report: Report)

    @Delete
    suspend fun delete(report: Report)
}
