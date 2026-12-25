package com.galmerom.seriesmovies

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.flow.first
import java.time.LocalDate

/**
 * Daily new-season check (SPEC 6.7): tag only inside the app, no push.
 * Uses stored next-season dates first; when the server function is connected
 * it also refreshes season dates through [TmdbClient]. Failures are reported
 * as non-fatals and never crash the worker.
 */
class NewSeasonWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val repository = FirestoreRepository(applicationContext)
        val tmdb: TmdbClient = ServerTmdbClient()
        return try {
            repository.ensureSignedIn()
            val today = LocalDate.now().toString()
            val items = repository.itemsFlow().first()
            for (item in items) {
                if (item.deleted || item.type != TitleType.SERIES) continue
                if (item.status == WatchStatus.DROPPED || item.status == WatchStatus.NOT_FOR_ME) continue
                var updated = item
                // A planned season whose air date has passed becomes «עונה חדשה!».
                val plannedDate = item.nextSeasonAirDate
                if (!plannedDate.isNullOrBlank() && plannedDate <= today &&
                    item.newSeasonAvailable?.seen != false
                ) {
                    updated = updated.copy(
                        newSeasonAvailable = NewSeasonInfo(
                            season = item.nextSeasonNumber ?: ((item.season ?: 0) + 1),
                            detectedAt = System.currentTimeMillis(),
                            seen = false,
                        ),
                    )
                }
                // Refresh from TMDB (via the server function) when available.
                runCatching {
                    val seasons = tmdb.seasonDates(item.tmdbId)
                    val released = seasons.filter {
                        !it.firstAirDate.isNullOrBlank() && it.firstAirDate <= today
                    }.maxByOrNull { it.season }
                    val upcoming = seasons.filter {
                        !it.firstAirDate.isNullOrBlank() && it.firstAirDate > today
                    }.minByOrNull { it.firstAirDate ?: "" }
                    if (released != null && released.season > (item.season ?: 0) &&
                        item.newSeasonAvailable?.season != released.season
                    ) {
                        updated = updated.copy(
                            newSeasonAvailable = NewSeasonInfo(
                                season = released.season,
                                detectedAt = System.currentTimeMillis(),
                                seen = false,
                            ),
                        )
                    }
                    if (upcoming != null) {
                        updated = updated.copy(
                            nextSeasonNumber = upcoming.season,
                            nextSeasonAirDate = upcoming.firstAirDate,
                        )
                    }
                }.onFailure {
                    if (it !is TmdbUnavailableException) {
                        ErrorReporter.report(applicationContext, it, "new_season_tmdb")
                    }
                }
                if (updated != item) {
                    repository.saveItem(updated, listOf("newSeasonAvailable", "nextSeasonAirDate"))
                }
            }
            Result.success()
        } catch (e: Exception) {
            ErrorReporter.report(applicationContext, e, "new_season_worker")
            Result.retry()
        }
    }

    companion object {
        const val UNIQUE_NAME = "new_season_daily_check"
    }
}
