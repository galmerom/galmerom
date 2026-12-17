package com.galmerom.karmielnow

import com.galmerom.karmielnow.domain.DealChain
import com.galmerom.karmielnow.domain.DealIndex
import com.galmerom.karmielnow.domain.Place
import com.galmerom.karmielnow.domain.chainsForPlace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DealsMatchPerfTest {
    @Test
    fun dealIndexMatchesManyPlacesQuickly() {
        val chains = (1..80).map { id ->
            DealChain(
                chainId = "c$id",
                nameHe = "רשת מזון $id",
                keys = listOf("מזון$id", "brand$id"),
                category = "food",
                localKarmiel = id % 3 == 0,
            )
        }
        val index = DealIndex(chains)
        val places = (1..500).map { n ->
            Place(
                id = "p$n",
                name = "קפה מזון${n % 80} בסניף $n",
                kind = "restaurant",
            )
        }
        val start = System.nanoTime()
        val hits = places.count { chainsForPlace(it, index).isNotEmpty() }
        val elapsedMs = (System.nanoTime() - start) / 1_000_000
        assertTrue(hits > 0)
        assertTrue("matching ${places.size} places took ${elapsedMs}ms", elapsedMs < 500)
    }

    @Test
    fun explicitDealChainIdsUseCatalogNotFoodFilterOnly() {
        val shop = DealChain(chainId = "shop", nameHe = "חנות", category = "retail")
        val index = DealIndex(listOf(shop))
        val place = Place(id = "p", name = "שם", kind = "restaurant", dealChainIds = listOf("shop"))
        assertEquals(listOf("shop"), chainsForPlace(place, index).map { it.chainId })
    }
}