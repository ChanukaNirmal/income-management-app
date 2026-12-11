package com.maxadvertising.padipata

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.maxadvertising.padipata.data.AgencyRepository
import com.maxadvertising.padipata.data.ProjectNotifier

/** Periodically checks the shared cloud so new projects arrive even when the app is closed. */
class ProjectSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val repo = AgencyRepository.get(applicationContext)
        val previous = repo.state.value.cloud.projects.map { it.id to it.status }.toSet()
        val fetched = repo.refresh()
        if (fetched.isFailure) {
            // Offline or service down: keep the schedule, retry on the next run.
            return if (runAttemptCount < 3) Result.retry() else Result.success()
        }
        val added = repo.state.value.cloud.projects.filter { p ->
            previous.none { it.first == p.id } || (p.status == com.incomebalance.core.ProjectStatus.CLAIMED &&
                previous.any { it.first == p.id && it.second == com.incomebalance.core.ProjectStatus.DUE })
        }
        val pending = repo.alerts.value.filter { alert -> added.any { it.id == alert.projectId } }
        if (pending.isNotEmpty()) {
            ProjectNotifier.notifyClaims(applicationContext, pending)
            repo.clearAlerts()
        }
        return Result.success()
    }
}
