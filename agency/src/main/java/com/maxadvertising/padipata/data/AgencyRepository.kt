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

    /**
     * Projects the owner has never been told about. The very first sync only records what exists,
     * and so does a whole rebuilt set of books, which must not arrive as a burst of alerts.
     */
    fun newProjects(cloud: CloudState): List<NewProjectAlert> {
        val seen = seenIds()
        if (isFirstSync()) return emptyList()
        val unseen = cloud.liveProjects.filter { it.id !in seen }
        if (unseen.size > RESEED_THRESHOLD) return emptyList()
        return unseen.map { NewProjectAlert(it.id, it.description, it.amount, it.date) }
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


    /**
     * Owner edits a payment he recorded. The partner app sees the new amount or note on its next
     * sync and asks for confirmation again, so a changed figure is never silently trusted.
     */
    suspend fun updatePayment(id: String, amount: Double, note: String): Result<Unit> {
        if (amount <= 0.0) return Result.failure(IllegalArgumentException("Invalid amount"))
        return changePayments(id) { payment ->
            if (payment.verified) payment
            else payment.copy(amount = amount, note = note.ifBlank { payment.note }, updatedAt = System.currentTimeMillis())
        }
    }

    /** Removing a payment in this app also removes it in the partner app, which follows the cloud. */
    suspend fun deletePayment(id: String): Result<Unit> = changePayments(id) { payment ->
        payment.copy(deleted = true, updatedAt = System.currentTimeMillis())
    }

    private suspend fun changePayments(id: String, change: (Payment) -> Payment): Result<Unit> {
        _state.value = _state.value.copy(loading = true, error = null)
        return try {
            val cloud = CloudStore.update { state ->
                state.copy(payments = state.payments.map { if (it.id == id) change(it) else it })
            }
            cache(cloud)
            _state.value = AgencyState(cloud = cloud, loading = false, error = null, lastSyncAt = System.currentTimeMillis())
            Result.success(Unit)
        } catch (e: Exception) {
            _state.value = _state.value.copy(loading = false, error = e.message ?: "Payment update failed")
            Result.failure(e)
        }
    }
    /** Owner records a lump sum he paid; the personal app verifies it against the bank SMS. */
    suspend fun recordPayment(amount: Double, note: String): Result<Unit> {
        if (amount <= 0.0) return Result.failure(IllegalArgumentException("Invalid amount"))
        val today = DateLabels.today()
        // The same amount on the same day is a repeat tap, not a second payment.
        if (_state.value.cloud.livePayments.any { it.date == today && kotlin.math.abs(it.amount - amount) < 0.01 }) {
            return Result.success(Unit)
        }
        _state.value = _state.value.copy(loading = true, error = null)
        return try {
            val cloud = CloudStore.update { state ->
                val now = System.currentTimeMillis()
                // The cloud may already hold it even when the cached copy did not show it.
                if (state.livePayments.any { it.date == today && kotlin.math.abs(it.amount - amount) < 0.01 }) {
                    return@update state
                }
                val payment = Payment(
                    id = "pay_owner_" + now + "_" + UUID.randomUUID().toString().take(6),
                    date = today,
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
        /** More unseen projects than this means the books were rebuilt, not a new job. */
        private const val RESEED_THRESHOLD = 20

        @Volatile private var instance: AgencyRepository? = null
        fun get(context: Context): AgencyRepository = instance ?: synchronized(this) {
            instance ?: AgencyRepository(context).also { instance = it }
        }
    }
}