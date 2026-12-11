package com.maxadvertising.padipata.data

import android.content.Context
import com.incomebalance.core.CloudState
import com.incomebalance.core.CloudStore
import com.incomebalance.core.DateLabels
import com.incomebalance.core.JsonCodec
import com.incomebalance.core.Payment
import com.incomebalance.core.Project
import com.incomebalance.core.SOURCE_OWNER
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.util.UUID

data class AgencyState(
    val cloud: CloudState = CloudState(),
    val loading: Boolean = false,
    val error: String? = null,
    val lastSyncAt: Long = 0L
)

data class NewProjectAlert(
    val projectId: String,
    val description: String,
    val amount: Double,
    val date: String
)

class AgencyRepository private constructor(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("agency_cache", Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(AgencyState(cloud = loadCache(), lastSyncAt = prefs.getLong("last_sync", 0L)))
    val state: StateFlow<AgencyState> = _state.asStateFlow()

    private val _alerts = MutableStateFlow<List<NewProjectAlert>>(emptyList())
    val alerts: StateFlow<List<NewProjectAlert>> = _alerts.asStateFlow()

    private fun loadCache(): CloudState {
        val raw = prefs.getString("cloud", null) ?: return CloudState()
        return runCatching { JsonCodec.cloudFromJson(JSONObject(raw)) }.getOrDefault(CloudState())
    }

    private fun cache(cloud: CloudState) {
        prefs.edit().putString("cloud", JsonCodec.cloudToJson(cloud).toString()).putLong("last_sync", System.currentTimeMillis()).apply()
    }

    private fun seenIds(): Set<String> = prefs.getStringSet("seen", emptySet())?.toSet() ?: emptySet()

    private fun markSeen(ids: Collection<String>) {
        val next = seenIds().toMutableSet()
        next.addAll(ids)
        val active = _state.value.cloud.projects.map { it.id }.toSet()
        next.retainAll(active)
        prefs.edit().putStringSet("seen", next).apply()
    }

    private fun isFirstSync(): Boolean = !prefs.getBoolean("seeded", false)

    private fun setSeeded() {
        prefs.edit().putBoolean("seeded", true).apply()
    }

    suspend fun refresh(): Result<Unit> {
        _state.value = _state.value.copy(loading = true, error = null)
        return try {
            val cloud = CloudStore.fetch()
            val fresh = notifyNewProjects(cloud)
            cache(cloud)
            _state.value = AgencyState(cloud = cloud, loading = false, error = null, lastSyncAt = System.currentTimeMillis())
            markSeen(cloud.liveProjects.map { it.id })
            if (fresh.isNotEmpty()) _alerts.value = _alerts.value + fresh
            Result.success(Unit)
        } catch (e: Exception) {
            _state.value = _state.value.copy(loading = false, error = e.message ?: "Cloud connection failed")
            Result.failure(e)
        }
    }

    /** Projects the owner has never been told about. The very first sync only records what exists. */
    fun newProjects(cloud: CloudState): List<NewProjectAlert> {
        val seen = seenIds()
        if (isFirstSync()) return emptyList()
        return cloud.liveProjects.filter { it.id !in seen }.map { NewProjectAlert(it.id, it.description, it.amount, it.date) }
    }

    private fun notifyNewProjects(cloud: CloudState): List<NewProjectAlert> {
        val fresh = newProjects(cloud)
        setSeeded()
        return fresh
    }

    fun dismissAlert(projectId: String) {
        _alerts.value = _alerts.value.filterNot { it.projectId == projectId }
    }

    fun clearAlerts() { _alerts.value = emptyList() }

    /** Owner records a lump sum he paid; the personal app verifies it against the bank SMS. */
    suspend fun recordPayment(amount: Double, note: String): Result<Unit> {
        if (amount <= 0.0) return Result.failure(IllegalArgumentException("Invalid amount"))
        _state.value = _state.value.copy(loading = true, error = null)
        return try {
            val cloud = CloudStore.update { state ->
                val now = System.currentTimeMillis()
                val payment = Payment(
                    id = "pay_owner_" + now + "_" + UUID.randomUUID().toString().take(6),
                    date = DateLabels.today(),
                    amount = amount,
                    note = note.ifBlank { "Max Advertising ගෙවීම" },
                    verified = false,
                    createdBy = SOURCE_OWNER,
                    updatedAt = now,
                    createdAt = now
                )
                state.copy(payments = state.payments + payment)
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
