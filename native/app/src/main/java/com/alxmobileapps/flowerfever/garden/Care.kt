package com.alxmobileapps.flowerfever.garden

import org.json.JSONArray
import org.json.JSONObject

/**
 * Garden care rules (Jan 2, 2027, the user's design):
 *  - Every animal helps the garden (see Farm.PETS): faster growing, more coins, more XP, or flowers that stay fresh longer.
 *  - A flower that is not picked within 12 hours of blooming wilts (+ hours from Ladybugs, Fireflies and the Bunny). A
 *    wilted flower stays in the bed and earns nothing until the player removes it.
 *  - No new planting for 7 days: a warning. From day 8 one animal leaves each day (cheapest first). Planting within 7
 *    days of an animal leaving brings it back; after 7 days away it is gone for good (a warning the day before).
 * Saved in save.farm: lastPlant (ms), leftN (animals that left since the last planting), away [{k, at}], wiltFrom (ms:
 * flowers that were ready before this update count their 12 hours from the first time the game opened with it).
 */
object Care {
    const val HOUR = 3600000L; const val DAY = 24 * HOUR
    const val FRESH = 12 * HOUR; const val WARN_DAYS = 7; const val BACK_DAYS = 7
    private val FRESH_H = mapOf("ladybug" to 1, "firefly" to 2, "bunny" to 3)

    fun away(f: JSONObject): JSONArray = f.optJSONArray("away") ?: JSONArray().also { f.put("away", it) }
    fun awayCount(f: JSONObject, k: String): Int { val a = f.optJSONArray("away") ?: return 0; var n = 0; for (i in 0 until a.length()) if (a.optJSONObject(i)?.optString("k") == k) n++; return n }
    fun owned(f: JSONObject, k: String) = f.optJSONObject("pets")?.optInt(k, 0) ?: 0
    /** animals in the garden now (owned and not away): these give their help and are drawn */
    fun here(f: JSONObject, k: String) = maxOf(0, owned(f, k) - awayCount(f, k))
    fun hereTotal(f: JSONObject) = Farm.PETS.sumOf { here(f, it.k) }

    fun freshMs(f: JSONObject) = FRESH + FRESH_H.entries.sumOf { (k, h) -> here(f, k) * h } * HOUR
    fun readyAt(p: JSONObject, f: JSONObject?) = maxOf(p.optLong("at") + p.optDouble("ms").toLong(), f?.optLong("wiltFrom") ?: 0L)
    fun wiltAt(p: JSONObject, f: JSONObject) = readyAt(p, f) + freshMs(f)

    /** the game is open: start the clocks for this update's first run, and let animals leave / go for good when their day came.
     *  Returns what happened since the last time, for a message in the garden. */
    class Event(val k: String, val gone: Boolean)
    fun tick(f: JSONObject, now: Long = System.currentTimeMillis()): List<Event> {
        if (!f.has("wiltFrom")) f.put("wiltFrom", now)
        if (!f.has("lastPlant")) f.put("lastPlant", now)
        val ev = ArrayList<Event>(); val last = f.optLong("lastPlant"); val a = away(f)
        while (hereTotal(f) > 0) {
            val at = last + (WARN_DAYS + 1 + f.optInt("leftN")) * DAY; if (now < at) break
            val pt = Farm.PETS.sortedBy { it.price }.first { here(f, it.k) > 0 }
            a.put(JSONObject().put("k", pt.k).put("at", at)); f.put("leftN", f.optInt("leftN") + 1); ev.add(Event(pt.k, false))
        }
        var i = 0
        while (i < a.length()) { val o = a.optJSONObject(i); if (o == null || now >= o.optLong("at") + BACK_DAYS * DAY) {
            if (o != null) { val pets = f.optJSONObject("pets"); if (pets != null) pets.put(o.optString("k"), maxOf(0, pets.optInt(o.optString("k")) - 1)); ev.add(Event(o.optString("k"), true)) }
            a.remove(i) } else i++ }
        return ev
    }
    /** something was planted: the animals that are away come back, and the 7 days start again. Returns who came back. */
    fun planted(f: JSONObject, now: Long = System.currentTimeMillis()): List<String> {
        tick(f, now); val a = away(f); val back = (0 until a.length()).mapNotNull { a.optJSONObject(it)?.optString("k") }
        f.put("away", JSONArray()); f.put("leftN", 0); f.put("lastPlant", now); return back
    }

    private val PLURAL = mapOf("bee" to "Honeybees", "monarch" to "Monarch butterflies", "ladybug" to "Ladybugs", "bluefly" to "Blue butterflies", "dragonfly" to "Dragonflies")
    /** "2 Honeybees, Ladybug" */
    fun names(ks: List<String>) = ks.groupingBy { it }.eachCount().entries.joinToString(", ") { (k, n) -> if (n > 1) "$n ${PLURAL[k] ?: petName(k)}" else petName(k) }
    fun backText(back: List<String>) = "Your ${names(back)} came back to your garden! 🐝"
    /** the message when the garden opens after animals left or went for good */
    fun eventText(ev: List<Event>): String {
        val left = ev.filter { !it.gone }.map { it.k }; val gone = ev.filter { it.gone }.map { it.k }
        val sb = StringBuilder()
        if (left.isNotEmpty()) sb.append("Your ${names(left)} left because nothing new was planted. Plant something within $BACK_DAYS days to bring ${if (left.size > 1) "them" else "it"} back.")
        if (gone.isNotEmpty()) { if (sb.isNotEmpty()) sb.append("\n\n"); sb.append("Your ${names(gone)} left for good.") }
        return sb.toString()
    }
    fun petName(k: String) = Farm.PETS.firstOrNull { it.k == k }?.n ?: k
    class Note(val id: Int, val title: String, val body: String, val at: Long)
    /** the reminders to set when the player leaves the game (ids 5..49) */
    fun notes(f: JSONObject, now: Long = System.currentTimeMillis()): List<Note> {
        val out = ArrayList<Note>()
        // flowers: the next one that blooms, and the next one that is about to wilt
        var nextReady = Long.MAX_VALUE; var nextWilt = Long.MAX_VALUE
        val holders = ArrayList<JSONObject>(); f.optJSONArray("beds")?.let { b -> for (i in 0 until b.length()) b.optJSONObject(i)?.takeIf { it.optInt("open") == 1 }?.let(holders::add) }
        f.optJSONObject("areas")?.let { ar -> for (k in ar.keys()) ar.optJSONObject(k)?.takeIf { it.optInt("open") == 1 }?.let(holders::add) }
        for (s in holders) { val pl = s.optJSONArray("plots") ?: continue; for (i in 0 until pl.length()) { val p = pl.optJSONObject(i) ?: continue
            val r = readyAt(p, f); val w = r + freshMs(f)
            if (r > now) nextReady = minOf(nextReady, r)
            if (w - 2 * HOUR > now) nextWilt = minOf(nextWilt, w - 2 * HOUR) } }
        val fh = freshMs(f) / HOUR
        if (nextReady != Long.MAX_VALUE) out.add(Note(5, "Your flowers are ready to pick 🌸", "Pick them within $fh hours, before they wilt.", nextReady))
        if (nextWilt != Long.MAX_VALUE) out.add(Note(6, "Your flowers will wilt in 2 hours! 🥀", "Pick them now to keep their coins.", nextWilt))
        // animals
        val last = f.optLong("lastPlant", now); var leftN = f.optInt("leftN"); var id = 10
        val here = HashMap<String, Int>(); for (p in Farm.PETS) here[p.k] = here(f, p.k)
        if (here.values.sum() > 0 && last + WARN_DAYS * DAY > now) out.add(Note(7, "Your garden animals are getting restless 🐝", "Plant something new today, or they will start to leave your garden.", last + WARN_DAYS * DAY))
        val a = away(f); for (i in 0 until a.length()) { val o = a.optJSONObject(i) ?: continue; val t = o.optLong("at") + (BACK_DAYS - 1) * DAY
            if (t > now && id < 50) out.add(Note(id++, "Last chance for your ${petName(o.optString("k"))} 🥺", "Plant something today, or your ${petName(o.optString("k"))} will leave for good.", t)) }
        while (here.values.sum() > 0 && id < 48) {
            val at = last + (WARN_DAYS + 1 + leftN) * DAY; val pt = Farm.PETS.sortedBy { it.price }.first { (here[it.k] ?: 0) > 0 }
            here[pt.k] = here[pt.k]!! - 1; leftN++
            if (at > now) out.add(Note(id++, "Your ${pt.n} left your garden 😢", "Plant something within $BACK_DAYS days to bring it back.", at))
            val fin = at + (BACK_DAYS - 1) * DAY; if (fin > now) out.add(Note(id++, "Last chance for your ${pt.n} 🥺", "Plant something today, or your ${pt.n} will leave for good.", fin))
        }
        return out
    }
}
