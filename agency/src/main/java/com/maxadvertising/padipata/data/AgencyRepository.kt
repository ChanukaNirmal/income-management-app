package com.maxadvertising.padipata.data

import android.content.Context
import com.incomebalance.core.CloudState
import com.incomebalance.core.CloudStore
import com.incomebalance.core.JsonCodec
import com.incomebalance.core.Payment
import com.incomebalance.core.ProjectStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

data class AgencyState(
    val cloud: CloudState = CloudState(),
    val loading: Boolean = false,
    val error: String? = null,
    val lastSyncAt: Long = 0L
)

class AgencyRepository private constructor(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("agency_cache", Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(AgencyState(cloud = loadCache(), lastSyncAt = prefs.getLong("last_sync", 0L)))
    val state: StateFlow<AgencyState> = _state.asStateFlow()

    private fun loadCache(): CloudState {
        val raw = prefs.getString("cloud", null) ?: return CloudState()
        return runCatching { JsonCodec.cloudFromJson(JSONObject(raw)) }.getOrDefault(CloudState())
    }

    private fun cache(cloud: CloudState) {
        prefs.edit().putString("cloud", JsonCodec.cloudToJson(cloud).toString()).putLong("last_sync", System.currentTimeMillis()).apply()
    }

    suspend fun refresh(): Result<Unit> {
        _state.value = _state.value.copy(loading = true, error = null)
        return try {
            val cloud = CloudStore.fetch()
            cache(cloud)
            _state.value = AgencyState(cloud = cloud, loading = false, error = null, lastSyncAt = System.currentTimeMillis())
            Result.success(Unit)
        } catch (e: Exception) {
            _state.value = _state.value.copy(loading = false, error = e.message ?: "Cloud connection failed")
            Result.failure(e)
        }
    }

    suspend fun markPaid(projectId: String): Result<Unit> {
        val current = _state.value.cloud.projects.firstOrNull { it.id == projectId }
            ?: return Result.failure(IllegalStateException("Project not found"))
        if (current.status != ProjectStatus.DUE) return Result.failure(IllegalStateException("This project is not pending payment"))
        _state.value = _state.value.copy(loading = true, error = null)
        return try {
            val cloud = CloudStore.update { state ->
                val now = System.currentTimeMillis()
                val projects = state.projects.map { p ->
                    if (p.id == projectId && p.status == ProjectStatus.DUE) {
                        p.copy(status = ProjectStatus.CLAIMED, claimedAt = now, updatedAt = now)
                    } else p
                }
                val changed = projects.firstOrNull { it.id == projectId }
                val payments = state.payments.toMutableList()
                if (changed != null && changed.status == ProjectStatus.CLAIMED) {
                    val payment = Payment(
                        id = "pay_${projectId}",
                        projectId = projectId,
                        amount = changed.amount,
                        status = ProjectStatus.CLAIMED,
                        claimedAt = changed.claimedAt,
                        updatedAt = changed.updatedAt
                    )
                    val idx = payments.indexOfFirst { it.projectId == projectId }
                    if (idx >= 0) payments[idx] = payment else payments.add(payment)
                }
                state.copy(projects = projects, payments = payments)
            }
            cache(cloud)
            _state.value = AgencyState(cloud = cloud, loading = false, error = null, lastSyncAt = System.currentTimeMillis())
            Result.success(Unit)
        } catch (e: Exception) {
            _state.value = _state.value.copy(loading = false, error = e.message ?: "Payment update failed")
            Result.failure(e)
        }
    }

    companion object {
        @Volatile private var instance: AgencyRepository? = null
        fun get(context: Context): AgencyRepository = instance ?: synchronized(this) {
            instance ?: AgencyRepository(context).also { instance = it }
        }
    }
}
