package com.yourapp.repository

import com.yourapp.dao.ReportDao
import com.yourapp.model.Report

class ReportRepository(private val reportDao: ReportDao) {
    suspend fun getById(id: Long): Report? = reportDao.getById(id)
    suspend fun getAll(): List<Report> = reportDao.getAll()
    suspend fun getByReporterId(reporterId: String): List<Report> = reportDao.getByReporterId(reporterId)
    suspend fun add(report: Report) { reportDao.insert(report) }
    suspend fun update(report: Report) { reportDao.update(report) }
    suspend fun delete(report: Report) { reportDao.delete(report) }
}
