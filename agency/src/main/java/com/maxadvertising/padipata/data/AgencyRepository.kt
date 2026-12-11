package com.maxadvertising.padipata.data

import android.content.Context
import com.incomebalance.core.CloudState
import com.incomebalance.core.CloudStore
import com.incomebalance.core.JsonCodec
import com.incomebalance.core.Payment
import com.incomebalance.core.Project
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

data class PaymentClaim(
    val projectId: String,
    val description: String,
    val amount: Double,
    val claimedAt: Long
)

class AgencyRepository private constructor(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("agency_cache", Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(AgencyState(cloud = loadCache(), lastSyncAt = prefs.getLong("last_sync", 0L)))
    val state: StateFlow<AgencyState> = _state.asStateFlow()

    private val _alerts = MutableStateFlow<List<PaymentClaim>>(emptyList())
    val alerts: StateFlow<List<PaymentClaim>> = _alerts.asStateFlow()

    private fun loadCache(): CloudState {
        val raw = prefs.getString("cloud", null) ?: return CloudState()
        return runCatching { JsonCodec.cloudFromJson(JSONObject(raw)) }.getOrDefault(CloudState())
    }

    private fun cache(cloud: CloudState) {
        prefs.edit().putString("cloud", JsonCodec.cloudToJson(cloud).toString()).putLong("last_sync", System.currentTimeMillis()).apply()
    }

    /** Projects the user has already been told about; anything else is a new alert. */
    private fun seenIds(): Set<String> = prefs.getStringSet("seen", emptySet())?.toSet() ?: emptySet()

    private fun markSeen(ids: Collection<String>) {
        val next = seenIds().toMutableSet()
        next.addAll(ids)
        val active = _state.value.cloud.projects.map { it.id }.toSet()
        next.retainAll(active)
        prefs.edit().putStringSet("seen", next).apply()
    }

    /** First sync after install only remembers current projects, it does not alert about them. */
    private fun isFirstSync(): Boolean = !prefs.getBoolean("seeded", false)

    private fun setSeeded() {
        prefs.edit().putBoolean("seeded", true).apply()
    }

    suspend fun refresh(): Result<Unit> {
        _state.value = _state.value.copy(loading = true, error = null)
        return try {
            val cloud = CloudStore.fetch()
            deliver(cloud)
            cache(cloud)
            _state.value = AgencyState(cloud = cloud, loading = false, error = null, lastSyncAt = System.currentTimeMillis())
            Result.success(Unit)
        } catch (e: Exception) {
            _state.value = _state.value.copy(loading = false, error = e.message ?: "Cloud connection failed")
            Result.failure(e)
        }
    }

    private fun deliver(cloud: CloudState) {
        val seen = seenIds()
        val previousStatus = _state.value.cloud.projects.associate { it.id to it.status }
        val fresh = cloud.projects.filter { p ->
            if (isFirstSync()) return@filter false
            val known = previousStatus[p.id]
            val newlyVisible = p.id !in seen || known == null
            newlyVisible || (p.status == ProjectStatus.CLAIMED && known == ProjectStatus.DUE)
        }
        setSeeded()
        if (fresh.isNotEmpty()) {
            val claims = fresh.map { PaymentClaim(it.id, it.description, it.amount, if (it.claimedAt > 0) it.claimedAt else System.currentTimeMillis()) }
            _alerts.value = _alerts.value + claims
            markSeen(fresh.map { it.id })
        }
    }

    fun dismissAlert(projectId: String) {
        _alerts.value = _alerts.value.filterNot { it.projectId == projectId }
    }

    fun clearAlerts() { _alerts.value = emptyList() }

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
            markSeen(listOf(projectId))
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
