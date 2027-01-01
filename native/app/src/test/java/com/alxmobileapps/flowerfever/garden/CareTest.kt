package com.alxmobileapps.flowerfever.garden

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Garden care (Jan 2027): animal help, wilting after 12 h (+ fresh hours), animals leaving / coming back / gone. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34])
class CareTest {
    private val H = Care.HOUR; private val D = Care.DAY; private val T0 = 1_800_000_000_000L
    private fun farm(pets: String = """{"bee":2,"ladybug":1,"bunny":1}""") = JSONObject().put("pets", JSONObject(pets)).put("lastPlant", T0).put("wiltFrom", 0L)
    private fun plot(readyAt: Long) = JSONObject().put("b", "daisy0").put("at", readyAt - 10 * 60000L).put("ms", 10 * 60000.0)

    @Test fun animalsHelp() {
        val f = farm("""{"bee":3,"songbird":1,"monarch":2,"bluefly":2,"hummingbird":1,"dragonfly":2,"ladybug":2,"firefly":1,"bunny":1}""")
        assertEquals(1.25, Farm.beeBonus(f), 1e-9); assertEquals(0.70, Farm.growMul(f), 1e-9)
        assertEquals((12 + 2 + 2 + 3) * H, Care.freshMs(f))
    }
    @Test fun wiltsAfterFreshHours() {
        val f = farm(); val p = plot(T0)                       // ladybug +1 h, bunny +3 h → 16 h
        assertEquals("ready", Farm.plotState(p, T0 + 15 * H, f)); assertEquals("wilted", Farm.plotState(p, T0 + 16 * H, f))
    }
    @Test fun flowersReadyBeforeTheUpdateGetTheirHoursFromIt() {
        val f = farm("{}").put("wiltFrom", T0 + 5 * D); val p = plot(T0)
        assertEquals("ready", Farm.plotState(p, T0 + 5 * D + 11 * H, f)); assertEquals("wilted", Farm.plotState(p, T0 + 5 * D + 12 * H, f))
    }
    @Test fun animalsLeaveOneADayCheapestFirst() {
        val f = farm()                                         // bee 120, ladybug 150, bunny 1800
        assertTrue(Care.tick(f, T0 + 7 * D + H).isEmpty())     // day 7: only the warning
        val ev = Care.tick(f, T0 + 9 * D + H)                  // day 8 and day 9
        assertEquals(listOf("bee", "bee"), ev.map { it.k }); assertEquals(0, Care.here(f, "bee")); assertEquals(1, Care.here(f, "ladybug"))
        assertEquals(1.0, Farm.beeBonus(f), 1e-9)              // away animals don't help
        assertEquals(listOf("ladybug"), Care.tick(f, T0 + 10 * D + H).map { it.k })
        assertTrue(Care.eventText(ev).startsWith("Your 2 Honeybees left"))
    }
    @Test fun plantingWithinAWeekBringsThemBack() {
        val f = farm(); Care.tick(f, T0 + 9 * D + H)
        val back = Care.planted(f, T0 + 12 * D)
        assertEquals(listOf("bee", "bee", "ladybug", "bunny").sorted(), back.sorted()); assertEquals(2, Care.here(f, "bee")); assertEquals(0, f.getJSONArray("away").length())
    }
    @Test fun afterAWeekAwayTheyAreGoneForGood() {
        val f = farm(); val ev = Care.tick(f, T0 + 15 * D + H)   // bee left day 8 → gone day 15
        assertTrue(ev.any { it.k == "bee" && it.gone }); assertEquals(1, Care.owned(f, "bee"))
        Care.planted(f, T0 + 15 * D + 2 * H); assertEquals(1, Care.owned(f, "bee"))
    }
    @Test fun remindersAreSet() {
        val f = farm(); val beds = JSONArray().put(JSONObject().put("open", 1).put("plots", JSONArray().put(plot(T0 + 2 * H)))); f.put("beds", beds)
        val n = Care.notes(f, T0 + H)
        assertTrue(n.any { it.id == 5 && it.at == T0 + 2 * H }); assertTrue(n.any { it.id == 6 && it.at == T0 + 2 * H + 16 * H - 2 * H })
        assertTrue(n.any { it.id == 7 && it.at == T0 + 7 * D }); assertTrue(n.any { it.title.startsWith("Your Honeybee left") && it.at == T0 + 8 * D })
        assertTrue(n.any { it.title.startsWith("Last chance for your Honeybee") && it.at == T0 + 14 * D })
    }
}
