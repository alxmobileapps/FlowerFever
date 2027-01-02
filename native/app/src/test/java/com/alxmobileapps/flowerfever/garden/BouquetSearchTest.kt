package com.alxmobileapps.flowerfever.garden

import androidx.test.core.app.ApplicationProvider
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BouquetSearchTest {
    private val am get() = ApplicationProvider.getApplicationContext<android.content.Context>().assets
    @Before fun load() { Farm.load(am); Bouquets.load(am) }
    private fun find(q: String) = Bouquets.finder.find(q).exact.map { no -> Bouquets.BQ.first { it.no == no }.n }

    @Test fun everyBouquetIsComplete() {
        assertEquals(176, Bouquets.BQ.size); assertEquals(176, Bouquets.BQ.map { it.no }.toSet().size); assertEquals(176, Bouquets.BQ.map { it.n }.toSet().size)
        for (b in Bouquets.BQ) { assertTrue(b.n, b.mean.isNotEmpty() && b.tags.isNotEmpty() && b.album in Bouquets.BQA.indices); assertNotNull(b.n, Bouquets.bqPic(b.img))
            for ((q, id) in b.ing) assertTrue("${b.n} $id", q > 0 && Farm.SEEDS.containsKey(id)) }
        for (a in Bouquets.BQA.indices) assertTrue(Bouquets.BQ.any { it.album == a })
    }
    @Test fun findsTheRightBouquet() {
        assertEquals("Grandma's Garden", find("granma").first()); assertEquals("Lily Anniversary", find("wife anniversary").first())
        assertEquals("Chicken Soup", find("sick friend").first()); assertEquals("Red Rose Valentine", find("red roses").first())
        assertEquals(setOf("In Loving Memory", "Peaceful Lilies", "Quiet Prayer"), find("funeral").toSet())
        assertFalse("In Loving Memory" in find("birthday")); assertTrue(find("xyzzy").isEmpty())
    }
    @Test fun basketKeepsOneAlbumAndTheLastBouquet() {
        val f = JSONObject(); val first = Bouquets.needOf(f); assertEquals(Bouquets.BQ.filter { it.album == 0 }.flatMap { b -> b.ing.map { it.second } }.toSet(), first.keys)
        val w = Bouquets.BQ.first { it.n == "Peony Palace" }; f.put("bqLast", w.no); assertTrue(Bouquets.needOf(f).keys.containsAll(w.ing.map { it.second }))
        val stk = JSONObject(); Bouquets.BQ.forEach { stk.put(it.no.toString(), 1) }; assertTrue(Bouquets.needOf(f.put("stk", stk)).isEmpty())
    }
}
