package com.alxmobileapps.flowerfever.garden

import android.content.res.AssetManager
import com.alxmobileapps.flowerfever.game.Save
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.*

/**
 * My Garden rules (the farm of the current game), working on the same save JSON (save.farm), so nothing changes for
 * players: seeds, beds, ponds/pergola/trees, houses, visitors, Garden Level, growing and picking.
 */
class Seed(val id: String, val n: String, val base: String, val t: String?, val cost: Int, val min: Int, val gain: Int, val xp: Int, val lv: Int, val r: String, val w: Int = 0, var ch: Int = 0)
class Bed(val n: String, val lv: Int, val coins: Int, val cells: List<FloatArray>, val box: FloatArray)
class XArea(val key: String, val n: String, val kind: String, val lv: Int, val coins: Int, val cells: List<FloatArray>, val box: FloatArray)

object Farm {
    const val OV_W = 725f; const val OV_H = 1249f; const val BD_W = 791f; const val BD_H = 1024f
    const val MOVE_COST = 10; const val FC_PER_GEM = 10; const val FC_SELL = 50; const val SELL_DAY = 5; const val WATER_XP = 2
    val SEEDS = LinkedHashMap<String, Seed>(); val SEED_IDS = ArrayList<String>(); val NEW_SEED_IDS = ArrayList<String>()
    private var loaded = false
    /** pct([l,t,r,b], W, H) → [l,t,w,h] in % */
    fun pct(r: FloatArray, W: Float, H: Float) = floatArrayOf(r[0] / W * 100, r[1] / H * 100, (r[2] - r[0]) / W * 100, (r[3] - r[1]) / H * 100)
    private fun f(vararg v: Int) = FloatArray(v.size) { v[it].toFloat() }
    val BED_CELLS = listOf(f(91,218,288,356), f(306,218,504,356), f(519,218,718,356), f(62,376,276,524), f(296,376,511,524), f(524,376,741,524), f(38,545,268,716), f(288,545,511,700), f(532,545,761,716)).map { pct(it, BD_W, BD_H) }
    val BEDS: List<Bed> = listOf(
        Triple("Front bed", intArrayOf(1, 0), listOf(f(196,557,314,628), f(325,557,440,628), f(449,557,567,628), f(178,640,308,717), f(320,640,442,717), f(455,640,586,717), f(157,729,300,830), f(313,729,447,818), f(461,729,606,830))),
        Triple("Left bed", intArrayOf(2, 150), listOf(f(50,345,105,368), f(112,345,170,368), f(180,345,240,368), f(45,378,105,405), f(110,378,172,405), f(180,378,245,405), f(38,416,103,445), f(108,416,175,445), f(180,416,250,445))),
        Triple("Right bed", intArrayOf(4, 300), listOf(f(515,345,565,370), f(575,345,623,370), f(632,345,682,370), f(510,380,567,408), f(575,380,627,408), f(637,380,690,408), f(505,417,568,447), f(577,417,631,447), f(640,417,700,447)))
    ).map { (n, lc, cells) -> val box = floatArrayOf(cells.minOf { it[0] }, cells.minOf { it[1] }, cells.maxOf { it[2] }, cells.maxOf { it[3] })
        Bed(n, lc[0], lc[1], cells.map { pct(it, OV_W, OV_H) }, pct(box, OV_W, OV_H)) }
    val XAREAS: LinkedHashMap<String, XArea> = linkedMapOf(
        "pond-1" to XArea("pond-1", "Left pond", "water", 4, 350, listOf(f(52, 1050, 124, 1106), f(96, 1056, 168, 1112)).map { pct(it, OV_W, OV_H) }, pct(f(4, 1046, 168, 1126), OV_W, OV_H)),
        "pond-2" to XArea("pond-2", "Right pond", "water", 6, 650, listOf(f(541, 1050, 613, 1106), f(585, 1056, 657, 1112)).map { pct(it, OV_W, OV_H) }, pct(f(544, 1046, 712, 1126), OV_W, OV_H)),
        "arch" to XArea("arch", "Pergola", "hanging", 7, 950, listOf(f(230, 1010, 306, 1104), f(408, 1010, 484, 1104)).map { pct(it, OV_W, OV_H) }, pct(f(214, 1000, 512, 1112), OV_W, OV_H)),
        "tree-left" to XArea("tree-left", "Left tree", "tree", 10, 1400, listOf(f(-4, 168, 150, 332)).map { pct(it, OV_W, OV_H) }, pct(f(0, 60, 150, 336), OV_W, OV_H)),
        "tree-right" to XArea("tree-right", "Right tree", "tree", 12, 1800, listOf(f(576, 168, 730, 332)).map { pct(it, OV_W, OV_H) }, pct(f(576, 60, 725, 336), OV_W, OV_H)))
    /** id, name, Garden Level, price, sprite w, h */
    class House(val k: String, val n: String, val lv: Int, val price: Int, val w: Int, val h: Int)
    val HOUSES = listOf(House("h1", "Straw Hut", 1, 0, 367, 379), House("h2", "Log Cabin", 2, 150, 408, 415), House("h3", "Tulip Cottage", 3, 300, 402, 420), House("h4", "Lavender Cottage", 4, 500, 420, 407),
        House("h5", "Rose Porch Cottage", 6, 800, 420, 397), House("h6", "Marigold Farmhouse", 7, 1200, 420, 348), House("h7", "Hydrangea Townhouse", 8, 1700, 416, 413), House("h8", "Iris Mill House", 10, 2400, 420, 364),
        House("h9", "Peony Villa", 11, 3200, 420, 378), House("h10", "Sunflower Lodge", 12, 4200, 420, 307), House("h11", "Magnolia Manor", 14, 5500, 393, 420), House("h12", "Moonflower Manor", 15, 7000, 420, 407),
        House("h13", "Rainbow Chateau", 17, 9000, 404, 420), House("h14", "Crystal Conservatory", 18, 11500, 420, 385), House("h15", "Royal Bloom Palace", 20, 14500, 420, 366), House("h16", "Wisteria Tower House", 21, 18500, 418, 420),
        House("h17", "Glasshouse Mansion", 22, 23500, 420, 356), House("h18", "Lotus Pavilion", 24, 30000, 420, 375), House("h19", "Camellia Castle", 26, 39000, 420, 403), House("h20", "Orchid Palace", 28, 50000, 420, 313))
    fun houseBox(k: String): FloatArray {
        val i = max(0, HOUSES.indexOfFirst { it.k == k }); val h = HOUSES[i]; val t = i.toFloat() / (HOUSES.size - 1)
        var w = 265 + t * 175; var ht = w * h.h / h.w; if (ht > 305) { ht = 305f; w = ht * h.w / h.h }
        val cx = 362f; val bottom = 318f; return pct(floatArrayOf(cx - w / 2, bottom - ht, cx + w / 2, bottom), OV_W, OV_H)
    }
    /** id, name, Garden Level, price, max owned, what it does, kind of moving */
    class Pet(val k: String, val n: String, val lv: Int, val price: Int, val max: Int, val what: String, val kind: String)
    val PETS = listOf(Pet("bee", "Honeybee", 1, 120, 3, "+5% coins from every flower you pick", "bee"), Pet("monarch", "Monarch butterfly", 2, 400, 2, "Flowers grow 5% faster", "flutter"),
        Pet("ladybug", "Ladybug", 3, 150, 2, "Flowers stay fresh 1 hour longer", "walk"), Pet("bluefly", "Blue butterfly", 5, 700, 2, "Flowers grow 5% faster", "flutter"),
        Pet("dragonfly", "Dragonfly", 7, 500, 2, "+5% Garden XP from every flower you pick", "dart"), Pet("firefly", "Fireflies", 9, 700, 1, "Flowers stay fresh 2 hours longer", "glow"),
        Pet("songbird", "Bluebird", 11, 1000, 1, "+10% coins from every flower you pick", "bird"), Pet("hummingbird", "Hummingbird", 13, 1300, 1, "Flowers grow 10% faster", "hover"),
        Pet("bunny", "Bunny", 15, 1800, 1, "Flowers stay fresh 3 hours longer", "hop"))
    val PET_SIZE = mapOf("bee" to 9f, "monarch" to 10f, "bluefly" to 10f, "ladybug" to 6.5f, "dragonfly" to 12f, "firefly" to 5.5f, "songbird" to 11f, "hummingbird" to 11f, "bunny" to 12f)
    val RARITY_ORDER = mapOf("Common" to 0, "Uncommon" to 1, "Rare" to 2, "Epic" to 3, "Legendary" to 4)
    val PLANT_XP = mapOf("Common" to 1, "Uncommon" to 2, "Rare" to 4, "Epic" to 6, "Legendary" to 10)

    fun load(am: AssetManager) {
        if (loaded) return; loaded = true
        val old = listOf(
            "daisy0|White Daisy|daisy|5|5|8|1|1|Common", "tulip0|Pink Tulip|tulip|5|5|8|1|1|Common", "daisy1|Pink Daisy|daisy|6|5|9|1|1|Common", "daisy2|Yellow Daisy|daisy|6|5|9|1|1|Common",
            "marigold0|Orange Marigold|marigold|6|10|10|1|2|Common", "daisy3|Sky Daisy|daisy|6|10|10|1|2|Common", "tulip1|Red Tulip|tulip|7|10|11|1|3|Common", "daisy4|Purple Daisy|daisy|7|10|11|1|3|Common",
            "tulip2|Yellow Tulip|tulip|8|10|12|1|4|Common", "daisy5|Orange Daisy|daisy|8|15|14|2|5|Common", "sunflower0|Golden Sunflower|sunflower|8|15|14|2|5|Common", "tulip3|White Tulip|tulip|9|15|15|2|6|Uncommon",
            "marigold1|Lemon Marigold|marigold|9|20|17|2|6|Uncommon", "tulip4|Purple Tulip|tulip|10|20|18|2|7|Uncommon", "marigold2|Red Marigold|marigold|10|20|18|2|7|Uncommon", "tulip5|Orange Tulip|tulip|11|30|22|3|8|Uncommon",
            "rose0|Red Rose|rose|12|30|23|3|9|Uncommon", "marigold3|Cream Marigold|marigold|12|30|23|3|9|Uncommon", "sunflower1|Lemon Sunflower|sunflower|13|30|24|3|10|Uncommon", "marigold4|Pink Marigold|marigold|14|45|30|4|10|Uncommon",
            "sunflower2|Orange Sunflower|sunflower|14|45|30|4|11|Uncommon", "marigold5|Plum Marigold|marigold|15|45|31|4|12|Uncommon", "iris0|Purple Iris|iris|16|60|36|5|12|Rare", "sunflower3|Red Sunflower|sunflower|17|60|37|5|13|Rare",
            "rose1|Pink Rose|rose|18|60|38|5|13|Rare", "sunflower4|White Sunflower|sunflower|18|60|38|5|14|Rare", "rose2|Yellow Rose|rose|19|90|47|8|14|Rare", "sunflower5|Chocolate Sunflower|sunflower|21|90|49|8|15|Rare",
            "lavender0|English Lavender|lavender|22|90|50|8|16|Rare", "rose3|White Rose|rose|23|120|59|10|16|Rare", "iris1|Blue Iris|iris|24|120|60|10|17|Rare", "rose4|Coral Rose|rose|25|120|61|10|17|Rare",
            "iris2|Apricot Iris|iris|27|180|78|14|18|Epic", "rose5|Blue Rose|rose|28|180|79|14|18|Epic", "hydrangea0|Blue Hydrangea|hydrangea|30|180|81|14|19|Epic", "iris3|White Iris|iris|31|240|96|17|20|Epic",
            "lavender1|Pink Lavender|lavender|33|240|98|17|20|Epic", "iris4|Pink Iris|iris|35|240|100|17|21|Epic", "lavender2|White Lavender|lavender|37|300|115|21|21|Epic", "iris5|Black Iris|iris|38|300|116|21|22|Epic",
            "peony0|Pink Peony|peony|41|360|132|24|23|Epic", "lavender3|Blue Lavender|lavender|43|360|134|24|23|Epic", "hydrangea1|Pink Hydrangea|hydrangea|45|480|161|31|24|Epic", "lavender4|Royal Lavender|lavender|47|480|163|31|24|Legendary",
            "hydrangea2|Purple Hydrangea|hydrangea|50|600|189|37|25|Legendary", "lavender5|Rose Lavender|lavender|53|600|192|37|25|Legendary", "hydrangea3|White Hydrangea|hydrangea|55|720|218|43|26|Legendary", "peony1|White Peony|peony|58|720|221|43|27|Legendary",
            "hydrangea4|Lime Hydrangea|hydrangea|62|900|258|52|27|Legendary", "peony2|Red Peony|peony|65|900|261|52|28|Legendary", "hydrangea5|Red Hydrangea|hydrangea|68|1080|296|61|28|Legendary", "peony3|Coral Peony|peony|72|1200|322|67|29|Legendary",
            "peony4|Yellow Peony|peony|76|1200|326|67|29|Legendary", "peony5|Purple Peony|peony|80|1440|371|78|30|Legendary")
        for (l in old) { val a = l.split("|"); SEEDS[a[0]] = Seed(a[0], a[1], a[2], null, a[3].toInt(), a[4].toInt(), a[5].toInt(), a[6].toInt(), a[7].toInt(), a[8]); SEED_IDS.add(a[0]) }
        val XRATE = mapOf("water" to mapOf("Uncommon" to 110, "Rare" to 120, "Epic" to 130), "hanging" to mapOf("Uncommon" to 115, "Rare" to 125, "Epic" to 135, "Legendary" to 145), "tree" to mapOf("Uncommon" to 125, "Rare" to 140, "Epic" to 155, "Legendary" to 170))
        val XXP = mapOf("Uncommon" to 4f, "Rare" to 4.5f, "Epic" to 5f, "Legendary" to 5.5f)
        val arr = JSONArray(am.open("garden/plants.json").bufferedReader().readText())
        for (i in 0 until arr.length()) { val p = arr.getJSONObject(i); val type = p.getString("type"); val rar = p.getString("rarity"); val mins = p.getInt("minutes"); val cost = p.getInt("cost")
            val rate = if (type != "ground") XRATE[type]?.get(rar) else null
            val gain = if (rate != null) cost + jsRound(rate * mins / 60.0) else p.getInt("gain")
            val xp = if (rate != null) max(1, jsRound(XXP[rar]!! * mins / 60.0)) else if (rar == "Common") 1 else p.getInt("xp")
            val id = p.getString("id"); SEEDS[id] = Seed(id, p.getString("name"), type, type, cost, mins, gain, xp, p.getInt("level"), rar, if (rar == "Legendary") 2 else if (rar == "Epic") 1 else 0); NEW_SEED_IDS.add(id) }
        for ((r, first, span) in listOf(Triple("Rare", 1, 6), Triple("Epic", 7, 7), Triple("Legendary", 14, 7))) for (t in listOf("ground", "water", "hanging", "tree")) {
            val ids = NEW_SEED_IDS.filter { SEEDS[it]!!.r == r && SEEDS[it]!!.t == t }.sortedBy { SEEDS[it]!!.lv }   // stable, like Array.sort
            ids.forEachIndexed { i, k -> SEEDS[k]!!.ch = first + floor(i.toDouble() * span / ids.size).toInt() } }
    }
    fun jsRound(x: Double) = floor(x + .5).toInt()
    fun seedsFor(kind: String): List<String> = (if (NEW_SEED_IDS.isNotEmpty()) NEW_SEED_IDS.filter { SEEDS[it]!!.t == kind } else if (kind == "ground") SEED_IDS else emptyList())
        .sortedWith(compareBy<String>({ RARITY_ORDER[SEEDS[it]!!.r] ?: 9 }, { SEEDS[it]!!.lv }, { SEEDS[it]!!.cost }))
    fun brImg(k: String) = if (SEEDS[k]?.t != null) "garden/$k.webp" else "art/farm_br_$k.webp"

    // ---------- the save ----------
    fun farm(save: Save): JSONObject {
        val f = save.farm(); cur = f
        if (HOUSES.none { it.k == f.optString("house") }) { f.put("house", "h1"); f.put("houses", JSONArray().put("h1")) }
        val beds = f.optJSONArray("beds") ?: JSONArray().also { f.put("beds", it) }
        for (i in BEDS.indices) { val s = beds.optJSONObject(i) ?: JSONObject().put("open", 0).also { beds.put(i, it) }
            if (!s.has("plots")) s.put("plots", JSONArray().apply { repeat(9) { put(JSONObject.NULL) } })
            if (s.has("types")) { val ty = s.getJSONArray("types"); val pl = s.getJSONArray("plots"); for (j in 0 until pl.length()) { val p = pl.optJSONObject(j); if (p != null && !p.has("b")) p.put("b", ty.optString(j) + "0") }; s.remove("types") } }
        val areas = f.optJSONObject("areas") ?: JSONObject().also { f.put("areas", it) }
        for ((k, a) in XAREAS) { val s = areas.optJSONObject(k) ?: JSONObject().put("open", 0).also { areas.put(k, it) }
            if (!s.has("plots")) s.put("plots", JSONArray().apply { repeat(a.cells.size) { put(JSONObject.NULL) } }) }
        return f
    }
    class Level(val lv: Int, val xp: Int, val need: Int)
    fun level(xp0: Int): Level { var xp = xp0; var lv = 1; var need = 15; while (xp >= need) { xp -= need; lv++; need = 10 + 5 * lv }; return Level(lv, xp, need) }
    fun chaptersDone(save: Save, chapters: Int): Int { var n = 0; for (c in 0 until chapters) if (save.stars(c * 25 + 24) > 0) n++; return n }
    /** the garden of the current game (set by farm()): wilting needs its animals and wiltFrom */
    var cur: JSONObject? = null
    fun plotState(p: JSONObject?, now: Long = System.currentTimeMillis(), f: JSONObject? = cur): String { if (p == null) return "empty"; val left = p.optLong("at") + p.optDouble("ms").toLong() - now
        return if (left <= 0) (if (f != null && now >= Care.wiltAt(p, f)) "wilted" else "ready") else if (1 - left.toDouble() / p.optDouble("ms") < .5) "sprout" else "bud" }
    fun plotImg(p: JSONObject?, st: String) = if (st == "empty" || p == null) null else if (st == "sprout") "art/farm_img_sprout.webp" else if (st == "bud") "art/farm_img_bud.webp" else brImg(p.optString("b"))
    fun fmtLeft(ms: Long): String { val s = max(0L, ceil(ms / 1000.0).toLong()); val h = s / 3600; val m = (s / 60) % 60; return if (h > 0) "${h}h ${m}m" else if (m > 0) "${m}m ${s % 60}s" else "${s}s" }
    fun sellXP(sd: Seed) = if (sd.t != null) sd.xp else mapOf("Common" to 1, "Uncommon" to 2, "Rare" to 4, "Epic" to 5, "Legendary" to 7)[sd.r] ?: 1
    fun buyXP(price: Int) = ceil(price / 100.0).toInt()
    fun petCount(f: JSONObject, id: String) = f.optJSONObject("pets")?.optInt(id, 0) ?: 0
    fun petPrice(p: Pet, n: Int) = jsRound(p.price * (1 + n * .5) / 10) * 10
    // only the animals in the garden now help (Care: animals that left are away)
    fun beeBonus(f: JSONObject) = 1 + .05 * Care.here(f, "bee") + .10 * Care.here(f, "songbird")
    fun growMul(f: JSONObject) = 1 - .05 * (Care.here(f, "monarch") + Care.here(f, "bluefly")) - .10 * Care.here(f, "hummingbird")
    fun pickXP(sd: Seed, f: JSONObject) = max(1, jsRound(sellXP(sd) * (1 + .05 * Care.here(f, "dragonfly"))))
    fun sellLeft(f: JSONObject, today: String): Int { val s = f.optJSONObject("sold"); return if (s != null && s.optString("d") == today) max(0, SELL_DAY - s.optInt("n")) else SELL_DAY }
    fun plots(s: JSONObject): JSONArray = s.getJSONArray("plots")
    fun plot(s: JSONObject, i: Int): JSONObject? = plots(s).optJSONObject(i)
}
