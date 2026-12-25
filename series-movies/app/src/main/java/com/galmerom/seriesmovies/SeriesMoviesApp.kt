package com.galmerom.seriesmovies

import android.app.Application
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

/**
 * Application entry point (SPEC 12.4): CrashReporter is installed here, in
 * Application.onCreate, before any activity starts.
 */
class SeriesMoviesApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashReporter.setStage("application_on_create")
        CrashReporter.install(this)
        // Firestore offline persistence is enabled before any other use.
        runCatching { FirestoreRepository.enableOfflinePersistence() }
            .onFailure { ErrorReporter.report(this, it, "firestore_persistence") }
        // Upload a crash saved by a previous run, if any.
        CrashReporter.flushPending(this)
        scheduleNewSeasonCheck()
    }

    /** SPEC 6.7: once a day in the background, tag only — no push notifications. */
    private fun scheduleNewSeasonCheck() {
        runCatching {
            val request = PeriodicWorkRequestBuilder<NewSeasonWorker>(1, TimeUnit.DAYS)
                .setConstraints(
                    Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build(),
                )
                .build()
            WorkManager.getInstance(this).enqueueUniquePeriodicWork(
                NewSeasonWorker.UNIQUE_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }.onFailure { ErrorReporter.report(this, it, "workmanager_schedule") }
    }
}
