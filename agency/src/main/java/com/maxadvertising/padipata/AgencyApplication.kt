package com.maxadvertising.padipata

import android.app.Application
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.maxadvertising.padipata.data.AgencyRepository
import com.maxadvertising.padipata.data.ProjectNotifier
import java.util.concurrent.TimeUnit

class AgencyApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        AgencyRepository.get(this)
        ProjectNotifier.ensureChannel(this)
        scheduleChecks()
    }

    /** Background check every 15 minutes (Android minimum) so new projects reach this phone. */
    private fun scheduleChecks() {
        val request = PeriodicWorkRequestBuilder<ProjectSyncWorker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        runCatching {
            WorkManager.getInstance(this).enqueueUniquePeriodicWork(
                "project-sync",
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
