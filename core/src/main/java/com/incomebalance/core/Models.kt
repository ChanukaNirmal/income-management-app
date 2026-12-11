package com.incomebalance.core

import org.json.JSONArray
import org.json.JSONObject

enum class TransactionType { INCOME, EXPENSE }

enum class ProjectStatus { DUE, CLAIMED, VERIFIED }

data class Project(
    val id: String,
    val date: String,
    val description: String,
    val amount: Double,
    val status: ProjectStatus = ProjectStatus.DUE,
    val claimedAt: Long = 0L,
    val verifiedAt: Long = 0L,
    val verificationSmsId: String? = null,
    val updatedAt: Long = 0L,
    val createdAt: Long = 0L
)

data class Payment(
    val id: String,
    val projectId: String,
    val amount: Double,
    val status: ProjectStatus = ProjectStatus.CLAIMED,
    val claimedAt: Long = 0L,
    val verifiedAt: Long = 0L,
    val verifiedSmsId: String? = null,
    val updatedAt: Long = 0L
)

data class CloudState(
    val schema: Int = 1,
    val agency: String = "Max Advertising",
    val updatedAt: Long = 0L,
    val projects: List<Project> = emptyList(),
    val payments: List<Payment> = emptyList()
)
