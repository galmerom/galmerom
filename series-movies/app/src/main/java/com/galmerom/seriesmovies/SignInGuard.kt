package com.galmerom.seriesmovies

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Single-flight guard for the anonymous sign-in (task 075 part D).
 *
 * On first launch `AppShell` and `NewSeasonWorker` can both call
 * `ensureSignedIn()` at the same time; both saw `currentUser == null` and
 * each created an anonymous Firebase account. This guard makes the
 * check-and-sign-in atomic per process: the first caller signs in, every
 * concurrent caller waits on the shared [Mutex] and then re-checks
 * `currentUser`, finds the persisted user, and never signs in again.
 *
 * Pure JVM logic (no Android/Firebase types) so it is unit-testable.
 */
class SingleFlightSignInGuard {
    private val mutex = Mutex()

    /**
     * Returns the current user if one already exists (including a persisted
     * user restored by Firebase); otherwise runs [signIn] exactly once even
     * under concurrent callers, re-checking [currentUser] after acquiring
     * the lock.
     */
    suspend fun <T> ensure(currentUser: () -> T?, signIn: suspend () -> T): T {
        currentUser()?.let { return it }
        return mutex.withLock {
            currentUser()?.let { return@withLock it }
            signIn()
        }
    }
}
