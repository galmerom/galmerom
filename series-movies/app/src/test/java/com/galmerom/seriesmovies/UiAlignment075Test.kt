package com.galmerom.seriesmovies

import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

/** Task 075: single-flight sign-in, movie collections tab, rating stepper. */
class UiAlignment075Test {

    @Test
    fun concurrentFirstLaunchSignsInExactlyOnce() = runBlocking {
        val guard = SingleFlightSignInGuard()
        var currentUser: String? = null
        val signIns = AtomicInteger(0)
        val signIn: suspend () -> String = {
            delay(50)
            val uid = "anon-" + signIns.incrementAndGet()
            currentUser = uid
            uid
        }
        // AppShell + NewSeasonWorker racing on first launch.
        val first = async { guard.ensure({ currentUser }, signIn) }
        val second = async { guard.ensure({ currentUser }, signIn) }
        val third = async { guard.ensure({ currentUser }, signIn) }
        assertEquals("anon-1", first.await())
        assertEquals("anon-1", second.await())
        assertEquals("anon-1", third.await())
        assertEquals(1, signIns.get())
    }

    @Test
    fun persistedUserNeverSignsInAgain() = runBlocking {
        val guard = SingleFlightSignInGuard()
        val signIns = AtomicInteger(0)
        val result = guard.ensure(
            currentUser = { "persisted-uid" },
            signIn = {
                signIns.incrementAndGet()
                "new-uid"
            },
        )
        assertEquals("persisted-uid", result)
        assertEquals(0, signIns.get())
    }

    @Test
    fun failedSignInDoesNotBlockLaterRetry() = runBlocking {
        val guard = SingleFlightSignInGuard()
        var currentUser: String? = null
        var attempts = 0
        runCatching {
            guard.ensure({ currentUser }) {
                attempts++
                throw IllegalStateException("offline")
            }
        }
        val uid = guard.ensure({ currentUser }) {
            attempts++
            currentUser = "anon-retry"
            "anon-retry"
        }
        assertEquals("anon-retry", uid)
        assertEquals(2, attempts)
    }

    @Test
    fun movieCollectionsBelongToMoviesTab() {
        assertTrue(TitleLists.belongsToTab(TitleType.MOVIE, TitleType.MOVIE))
        assertTrue(TitleLists.belongsToTab(TitleType.MOVIE_COLLECTION, TitleType.MOVIE))
        assertFalse(TitleLists.belongsToTab(TitleType.SERIES, TitleType.MOVIE))
        assertTrue(TitleLists.belongsToTab(TitleType.SERIES, TitleType.SERIES))
        assertFalse(TitleLists.belongsToTab(TitleType.MOVIE_COLLECTION, TitleType.SERIES))
        assertEquals("97 סדרות", TitleLists.countLabel(97, TitleType.SERIES))
        assertEquals("23 סרטים", TitleLists.countLabel(23, TitleType.MOVIE))
    }

    @Test
    fun ratingStepperMovesHalfPointsAndClamps() {
        assertEquals(5.0, Ratings.step(null, Ratings.STEP))
        assertNull(Ratings.step(null, -Ratings.STEP))
        assertEquals(9.5, Ratings.step(9.0, Ratings.STEP))
        assertEquals(9.0, Ratings.step(9.5, -Ratings.STEP))
        assertEquals(10.0, Ratings.step(10.0, Ratings.STEP))
        assertEquals(1.0, Ratings.step(1.0, -Ratings.STEP))
    }

    @Test
    fun sortModesHaveShortOneLineLabels() {
        assertEquals("הכי חדש למעלה", SortMode.RECENT.shortHebrew)
        assertEquals("לפי ציון", SortMode.RATING.shortHebrew)
        assertEquals("א־ב", SortMode.ALPHABETICAL.shortHebrew)
    }
}
