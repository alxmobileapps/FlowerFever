package com.alxmobileapps.flowerfever.ui

import android.graphics.Bitmap
import kotlin.math.*

/**
 * The level map's garden pictures, ported line by line from the current game (MAP_THEMES, mapPoints, drawMapScene,
 * drawMapFlower). The same seeded random numbers are drawn in the same order, so every page looks the same.
 */
object MapArt {
    class F(val t: String, val ci: Int = 0, val col: String = "", val mid: String = "", val n: Int = 6, val sh: String = "round", val k: String = "")
    private fun SPR(ci: Int) = F("sprite", ci)
    private fun BLOOM(col: String, mid: String, n: Int = 6, sh: String = "round") = F("bloom", col = col, mid = mid, n = n, sh = sh)
    private fun T(t: String, col: String = "") = F(t, col = col)
    private fun PROP(k: String) = F("prop", k = k)
    class Theme(val lawn: List<String>, val road: List<F>, val beds: List<F>, val extra: String? = null, val arch: String? = null, val tree: String? = null, val shade: Float = 0f, val path: List<String>? = null, val night: Boolean = false, val water: Boolean = false, val mosaic: Boolean = false, val sky: String? = null,
        val props: List<String>? = null, val pk: Double = .42, val big: String? = null, val bigN: Int = 3, val sky2: String? = null, val bush: List<String>? = null, val edge: String? = null)
    val THEMES = listOf(
        Theme(listOf("#a3d36a", "#73b84c"), listOf(SPR(1), SPR(2), T("pot")), listOf(SPR(1), SPR(2), SPR(0)), sky = "#ffe7b0"),
        Theme(listOf("#8fd08a", "#5aa96a"), listOf(SPR(3), SPR(4)), listOf(SPR(3), SPR(4), SPR(1)), extra = "dew"),
        Theme(listOf("#7fbf5a", "#5fa543"), listOf(SPR(0), SPR(0), BLOOM("#ff8fb6", "#d94a7f", 7, "round")), listOf(SPR(0), BLOOM("#ff8fb6", "#d94a7f", 7)), arch = "#ff6f9e"),
        Theme(listOf("#6fb673", "#3f8a55"), listOf(T("bell", "#5b7cf0"), T("bell", "#7f95ff")), listOf(T("bell", "#5b7cf0"), SPR(4)), tree = "round", shade = .12f),
        Theme(listOf("#b6d46a", "#86b04a"), listOf(SPR(2), SPR(2)), listOf(SPR(2), SPR(1)), path = listOf("#c9925a", "#e8c08c", "#f5d7aa")),
        Theme(listOf("#9cc27a", "#6f9a58"), listOf(T("spike", "#9b6fd8"), T("spike", "#b38ae6")), listOf(T("spike", "#9b6fd8")), path = listOf("#b9a68c", "#e9dcc6", "#f7efe0")),
        Theme(listOf("#a6d46e", "#76b24c"), listOf(SPR(2), SPR(3), BLOOM("#fff", "#ffc531", 8, "daisy")), listOf(SPR(2), SPR(3), SPR(1)), extra = "bees"),
        Theme(listOf("#8cc79a", "#5d9e74"), listOf(SPR(5), BLOOM("#f4e1ff", "#a64dff", 5, "orchid")), listOf(SPR(5), BLOOM("#f4e1ff", "#a64dff", 5, "orchid")), path = listOf("#a8b6b8", "#e6eef0", "#ffffff"), extra = "glass"),
        Theme(listOf("#3f6f6a", "#244a4e"), listOf(BLOOM("#ffffff", "#e8f0ff", 5, "round"), SPR(4)), listOf(BLOOM("#ffffff", "#e8f0ff", 5)), night = true, extra = "pond", path = listOf("#7d8fb0", "#b8c6e0", "#d8e2f5")),
        Theme(listOf("#a8d46e", "#7ab24e"), listOf(SPR(0), SPR(1), SPR(2), SPR(3), SPR(4), SPR(5)), listOf(SPR(0), SPR(1), SPR(2), SPR(4), SPR(5)), extra = "hills"),
        Theme(listOf("#7fb862", "#558f45"), listOf(BLOOM("#fff2f6", "#f3a6c0", 6, "magnolia")), listOf(BLOOM("#fff2f6", "#f3a6c0", 6, "magnolia")), tree = "hedge"),
        Theme(listOf("#96c46a", "#5f9448"), listOf(BLOOM("#ff4f7a", "#b0103a", 12, "dahlia"), BLOOM("#ff9a3c", "#c25a00", 12, "dahlia")), listOf(BLOOM("#d94aa8", "#7a1060", 12, "dahlia")), extra = "hills"),
        Theme(listOf("#78c0b8", "#3f8f9a"), listOf(T("lotus")), listOf(T("lotus")), water = true, path = listOf("#8a5f3a", "#c99566", "#deb084")),
        Theme(listOf("#86bf68", "#5a9850"), listOf(BLOOM("#ffffff", "#ffe48a", 5, "star")), listOf(BLOOM("#ffffff", "#ffe48a", 5, "star")), path = listOf("#b9ab98", "#e6dccb", "#f5efe4"), tree = "round"),
        Theme(listOf("#8cc66c", "#5f9c4c"), listOf(BLOOM("#ffb3cc", "#ff7aa8", 10, "peony"), BLOOM("#ffd6e4", "#ff9cbf", 10, "peony")), listOf(BLOOM("#ffb3cc", "#ff7aa8", 10, "peony")), arch = "#e8467e"),
        Theme(listOf("#a2cc66", "#729e44"), listOf(BLOOM("#ff9b1f", "#d86400", 14, "pom"), BLOOM("#ffc531", "#e08a00", 14, "pom")), listOf(BLOOM("#ff9b1f", "#d86400", 14, "pom")), mosaic = true),
        Theme(listOf("#7cbf74", "#4f9a5c"), listOf(BLOOM("#e8344a", "#ffd23a", 7, "round"), BLOOM("#ff8fae", "#ffd23a", 7, "round")), listOf(BLOOM("#e8344a", "#ffd23a", 7)), extra = "falls"),
        Theme(listOf("#5f9e62", "#3a7246"), listOf(BLOOM("#c9a6ff", "#fff3a6", 6, "round"), T("mush")), listOf(SPR(5), T("mush")), tree = "round", extra = "fireflies", shade = .15f),
        Theme(listOf("#7cbc5a", "#4f9440"), listOf(SPR(0), SPR(0)), listOf(SPR(0)), tree = "topiary", path = listOf("#c99a3a", "#f5e2b0", "#fff3d1")),
        Theme(listOf("#8fcf9a", "#5aa478"), listOf(SPR(5), SPR(0), BLOOM("#f4e1ff", "#a64dff", 5, "orchid")), listOf(SPR(5), SPR(4), SPR(0)), path = listOf("#a8b6b8", "#eef3f4", "#ffffff"), extra = "glass"),
        Theme(listOf("#54508f", "#3c6a58"), listOf(T("spike", "#a274e8"), BLOOM("#8f63e6", "#ffcf5a", 6, "star")), listOf(BLOOM("#b79bf5", "#7c5bd0", 6, "round"), T("spike", "#a274e8")), night = true, big = "gate", sky2 = "stars", path = listOf("#8d93b8", "#c3c7e2", "#dcdff2"), props = listOf("lamp", "wisteria")),
        Theme(listOf("#2f6b4c", "#1f4f45"), listOf(BLOOM("#ffe05a", "#f0a000", 6, "round"), BLOOM("#ffffff", "#ffc531", 8, "daisy")), listOf(BLOOM("#ffe05a", "#f0a000", 6, "round")), night = true, tree = "round", pk = .3, big = "jar", sky2 = "fireflies", path = listOf("#8a7a5c", "#c9b78e", "#e2d4b0"), props = listOf("jar", "fern")),
        Theme(listOf("#2c6f66", "#1d5552"), listOf(T("lotus"), PROP("reeds")), listOf(T("lotus"), T("spike", "#e070c8")), night = true, extra = "pond", big = "frogpad", path = listOf("#6d5a3f", "#b59870", "#d1b78f"), props = listOf("frogpad", "reeds")),
        Theme(listOf("#3b7150", "#28574a"), listOf(BLOOM("#ffe14d", "#f5a300", 5, "round"), BLOOM("#fff08a", "#f5a300", 5, "round")), listOf(BLOOM("#ffe14d", "#f5a300", 5, "round"), BLOOM("#ff9fc8", "#ffe14d", 5, "round")), night = true, pk = .34, big = "lamp", bigN = 4, path = listOf("#a9825a", "#e0bd8c", "#f2d9ae"), props = listOf("lamp")),
        Theme(listOf("#3f6e45", "#2a5440"), listOf(BLOOM("#ff5a4d", "#ffd23a", 7, "round"), PROP("lantern")), listOf(BLOOM("#ff5a4d", "#ffd23a", 7, "round"), BLOOM("#fff2e0", "#ffd23a", 5, "round")), night = true, pk = .6, big = "lanterntree", path = listOf("#9a7048", "#d4a878", "#eacb9c"), props = listOf("lanterntree", "lantern")),
        Theme(listOf("#2f4f86", "#2c6260"), listOf(BLOOM("#ffffff", "#ffc531", 9, "daisy"), SPR(4)), listOf(BLOOM("#4f8dff", "#1c3fa8", 9, "dahlia"), BLOOM("#ffffff", "#ffc531", 9, "daisy"), T("spike", "#9b7cf0")), night = true, big = "bigstar", sky2 = "milkyway", path = listOf("#8d93b8", "#c3c7e2", "#dcdff2")),
        Theme(listOf("#3d4a86", "#2a4a66"), listOf(PROP("iris"), PROP("iris"), PROP("reeds")), listOf(PROP("iris"), T("lotus")), night = true, extra = "pond", big = "reeds", sky2 = "mist", path = listOf("#6f6a8c", "#aaa6c6", "#c9c6de"), props = listOf("reeds")),
        Theme(listOf("#3f7a64", "#2a5a58"), listOf(T("bell", "#f4f8ff"), BLOOM("#ffffff", "#ffe48a", 5, "round")), listOf(T("bell", "#f4f8ff"), PROP("fern")), night = true, pk = .62, big = "birch", sky2 = "beams", path = listOf("#8d98a8", "#cdd6e0", "#e6ecf2"), props = listOf("birch")),
        Theme(listOf("#356449", "#234a41"), listOf(BLOOM("#ff86ad", "#c93a72", 10, "peony"), BLOOM("#fffaf0", "#ffd23a", 5, "round")), listOf(BLOOM("#ff86ad", "#c93a72", 10, "peony")), night = true, arch = "#ffffff", tree = "round", pk = .16, big = "owl", path = listOf("#846447", "#bd9871", "#d9ba94"), props = listOf("owl")),
        Theme(listOf("#27506a", "#1c3f52"), listOf(PROP("glowcap"), BLOOM("#a97bff", "#ffe48a", 5, "star")), listOf(PROP("glowcap"), T("bell", "#7fb8ff")), night = true, pk = .72, big = "glowcap", sky2 = "fireflies", path = listOf("#5a5f86", "#8f96bf", "#b4bada"), props = listOf("glowcap", "glowcap", "fern")),
        Theme(listOf("#24608c", "#1b4a74"), listOf(T("lotus"), SPR(4)), listOf(T("lotus"), BLOOM("#8fb4ff", "#5f7fe8", 8, "pom")), night = true, pk = .2, big = "moonpool", water = true, path = listOf("#6d4a30", "#b08258", "#cda078"), props = listOf("reeds")),
        Theme(listOf("#3a6a58", "#2b5050"), listOf(BLOOM("#ffffff", "#ffe48a", 5, "star")), listOf(BLOOM("#ffffff", "#ffe48a", 5, "star")), night = true, pk = .3, big = "fountain", path = listOf("#9b93b0", "#d8d2e4", "#efebf6"), props = listOf("urn")),
        Theme(listOf("#4a2f52", "#2f4a3c"), listOf(BLOOM("#d3122f", "#7a0018", 10, "peony"), SPR(0)), listOf(BLOOM("#d3122f", "#7a0018", 10, "peony")), night = true, arch = "#c8102e", pk = .34, big = "candle", path = listOf("#a3843f", "#dcc07c", "#f0dca4"), props = listOf("candle")),
        Theme(listOf("#47357a", "#33305f"), listOf(PROP("crystal"), PROP("crystal2")), listOf(BLOOM("#c79bff", "#fff", 5, "star")), night = true, pk = .8, big = "crystal", edge = "#4b3f80", path = listOf("#5d5488", "#9288bd", "#b5add8"), props = listOf("crystal", "crystal2"), bush = listOf("#6f64a0", "#3d3566")),
        Theme(listOf("#335f86", "#2f6a4c"), listOf(BLOOM("#ff7ab8", "#ffd23a", 8, "daisy"), BLOOM("#ffd3e8", "#ffd23a", 8, "daisy")), listOf(BLOOM("#ff7ab8", "#ffd23a", 8, "daisy"), SPR(4)), night = true, extra = "hills", big = "comet", sky2 = "stars", path = listOf("#8f7a5f", "#cbb491", "#e4d2b3")),
        Theme(listOf("#a9c4ea", "#7fa3d4"), listOf(BLOOM("#9fe0ff", "#f4fbff", 6, "star"), BLOOM("#d9f3ff", "#7cc4f5", 6, "round")), listOf(BLOOM("#9fe0ff", "#fff6c0", 6, "star")), night = true, pk = .5, big = "snowpine", sky2 = "snow", edge = "#dcebff", path = listOf("#6f8cb8", "#b9cfee", "#e2edfb"), props = listOf("snowpine"), bush = listOf("#ffffff", "#a8c4e8")),
        Theme(listOf("#2c5a78", "#25604f"), listOf(T("spike", "#c56bf0"), T("spike", "#6f8dff")), listOf(T("spike", "#c56bf0"), T("spike", "#6f8dff"), T("spike", "#ff8ad0")), night = true, sky2 = "aurora", path = listOf("#6f7f9c", "#aebcd4", "#cfdaea")),
        Theme(listOf("#4c3163", "#37303f"), listOf(BLOOM("#7d1232", "#2e0714", 14, "dahlia"), BLOOM("#a3173f", "#3d0a1b", 14, "dahlia")), listOf(BLOOM("#7d1232", "#2e0714", 14, "dahlia")), night = true, pk = .22, big = "manor", path = listOf("#77688a", "#b3a5c4", "#cfc4dc"), props = listOf("lamp")),
        Theme(listOf("#24604f", "#1b4a48"), listOf(PROP("queen")), listOf(PROP("queen"), BLOOM("#fff9e6", "#ffd23a", 10, "daisy")), night = true, pk = .4, big = "queen", sky2 = "stars", path = listOf("#84907c", "#c0cbb5", "#dbe4d0"), props = listOf("queen", "fern")),
        Theme(listOf("#3a56a0", "#2c4c80"), listOf(BLOOM("#8ea6ff", "#5a6fe0", 9, "pom"), BLOOM("#ffffff", "#ffd23a", 6, "star")), listOf(BLOOM("#8ea6ff", "#5a6fe0", 9, "pom"), BLOOM("#ffffff", "#ffd23a", 6, "star")), night = true, pk = .3, big = "palace", sky2 = "stars", path = listOf("#b9963f", "#f0dda2", "#fff1c9"), props = listOf("urn", "lamp")),
    )
    /** 25 node spots (in % of the scene) + the path's turning points, bottom to top; odd chapters are mirrored */
    fun mapPoints(chapter: Int): Pair<List<FloatArray>, List<FloatArray>> {
        val nodes = ArrayList<FloatArray>(); val path = ArrayList<FloatArray>(); path.add(floatArrayOf(84f, 104f))
        val xs = floatArrayOf(85f, 67.5f, 50f, 32.5f, 15f); val wig = floatArrayOf(0f, -2.2f, 1.4f, -1.6f, 1.8f)
        for (k in 0 until 5) { val y = 87 - k * 18.4f; val rev = k % 2 == 1
            for (j in 0 until 5) { val p = floatArrayOf(if (rev) xs[4 - j] else xs[j], y + wig[(j + k) % 5]); nodes.add(p); path.add(p) }
            if (k < 4) path.add(floatArrayOf(if (rev) 95f else 5f, y - 9.3f)) }
        path.add(floatArrayOf(16f, -6f))
        if (chapter % 2 == 0) return nodes to path
        return nodes.map { floatArrayOf(100 - it[0], it[1]) } to path.map { floatArrayOf(100 - it[0], it[1]) }
    }
    fun mix(a: String, b: String, t: Float) = mixHex(a, b, t)
    private fun mixHex(a: String, b: String, t: Float): String {
        val A = intArrayOf(a.substring(1, 3).toInt(16), a.substring(3, 5).toInt(16), a.substring(5, 7).toInt(16))
        val B = intArrayOf(b.substring(1, 3).toInt(16), b.substring(3, 5).toInt(16), b.substring(5, 7).toInt(16))
        return "#" + (0 until 3).joinToString("") { (A[it] + (B[it] - A[it]) * t).roundToInt().toString(16).padStart(2, '0') }
    }
    private fun ra(h: String, a: Float) = "rgba(${h.substring(1, 3).toInt(16)},${h.substring(3, 5).toInt(16)},${h.substring(5, 7).toInt(16)},$a)"

    fun drawMapFlower(g: Ctx, f: F, x: Float, y: Float, s: Float, rnd: () -> Double, sprites: Map<String, Bitmap>) {
        if (f.t == "prop") { NightArt.prop(g, f.k, x.toDouble(), (y + s * .4f).toDouble(), (s * .52f).toDouble()); return }
        if (f.t == "sprite") { sprites[f.ci.toString()]?.let { g.drawImage(it, x - s / 2, y - s / 2, s, s) }; return }
        g.save(); g.translate(x, y)
        when (f.t) {
            "bloom" -> {
                val r = s * .46f; val rot = (rnd() * TAU).toFloat(); val n = f.n
                val layers = if (f.sh == "peony" || f.sh == "dahlia" || f.sh == "pom") listOf(1f, .72f, .45f) else if (f.sh == "magnolia") listOf(1f, .6f) else listOf(1f)
                layers.forEachIndexed { li, k ->
                    g.fillStyle = if (li % 2 == 1) f.mid else f.col; if (f.sh == "pom") g.fillStyle = if (li > 0) f.col else f.mid
                    for (i in 0 until n) { val a = rot + i.toFloat() / n * TAU + li * .3f; g.save(); g.rotate(a); g.beginPath()
                        when (f.sh) { "star", "orchid" -> g.ellipse(r * k * .5f, 0, r * k * .55f, r * k * (if (f.sh == "orchid") .4f else .2f), 0, 0, TAU)
                            "dahlia", "daisy" -> g.ellipse(r * k * .55f, 0, r * k * .5f, r * k * .14f, 0, 0, TAU)
                            "magnolia" -> g.ellipse(r * k * .45f, 0, r * k * .55f, r * k * .3f, 0, 0, TAU)
                            else -> g.arc(r * k * .45f, 0, r * k * .45f, 0, TAU) }
                        g.fill(); g.strokeStyle = "rgba(80,20,40,.18)"; g.lineWidth = .8f; g.stroke(); g.restore() }
                }
                g.fillStyle = if (f.sh == "pom" || f.sh == "peony") f.mid else if (f.sh == "magnolia") "#f7d36b" else f.mid
                g.beginPath(); g.arc(0, 0, r * (if (f.sh == "daisy" || f.sh == "star") .28f else .22f), 0, TAU); g.fill()
                g.fillStyle = "rgba(255,255,255,.45)"; g.beginPath(); g.arc(-r * .25f, -r * .3f, r * .16f, 0, TAU); g.fill()
            }
            "spike" -> { g.strokeStyle = "#4f8a3a"; g.lineWidth = s * .06f; g.beginPath(); g.moveTo(0, s * .5f); g.lineTo(0, -s * .55f); g.stroke()
                for (i in 0 until 7) { val yy = s * .3f - i * s * .13f; val w = s * (.16f - i * .012f); g.fillStyle = if (i % 2 == 1) f.col else "#c9a6f5"; g.beginPath(); g.ellipse(-w * .5f, yy, w, w * .8f, 0, 0, TAU); g.ellipse(w * .5f, yy - s * .05f, w, w * .8f, 0, 0, TAU); g.fill() } }
            "bell" -> { g.strokeStyle = "#3f7a3a"; g.lineWidth = s * .05f; g.beginPath(); g.moveTo(-s * .1f, s * .5f); g.quadraticCurveTo(0, -s * .55f, s * .35f, -s * .35f); g.stroke()
                for (i in 0 until 4) { val u = .25f + i * .2f; val bx = -s * .1f + u * s * .45f; val by = s * .5f - u * s * .95f; g.fillStyle = f.col
                    g.beginPath(); g.moveTo(bx - s * .1f, by); g.quadraticCurveTo(bx, by - s * .22f, bx + s * .1f, by); g.lineTo(bx + s * .12f, by + s * .1f); g.lineTo(bx - s * .12f, by + s * .1f); g.closePath(); g.fill()
                    g.fillStyle = "rgba(255,255,255,.4)"; g.beginPath(); g.arc(bx - s * .03f, by - s * .02f, s * .03f, 0, TAU); g.fill() } }
            "lotus" -> { g.fillStyle = "#3f9a52"; g.beginPath(); g.ellipse(0, s * .18f, s * .5f, s * .3f, 0, .3, TAU - .3f); g.lineTo(0, s * .18f); g.fill()
                for ((a, k, c) in listOf(Triple(-1.1f, .9f, "#ff9cc2"), Triple(1.1f, .9f, "#ff9cc2"), Triple(-.55f, 1f, "#ffb9d2"), Triple(.55f, 1f, "#ffb9d2"), Triple(0f, 1.1f, "#ffd3e3"))) {
                    g.save(); g.rotate(a); g.fillStyle = c; g.beginPath(); g.moveTo(0, 0); g.quadraticCurveTo(s * .2f * k, -s * .25f * k, 0, -s * .5f * k); g.quadraticCurveTo(-s * .2f * k, -s * .25f * k, 0, 0); g.fill(); g.restore() } }
            "mush" -> { g.fillStyle = "#f3e7d3"; g.fillRect(-s * .08f, -s * .05f, s * .16f, s * .35f)
                g.fillStyle = "#e8344a"; g.beginPath(); g.ellipse(0, -s * .08f, s * .32f, s * .22f, 0, PI, 0); g.fill()
                g.fillStyle = "#fff"; for ((a, b) in listOf(-.15f to -.15f, .1f to -.2f, .18f to -.1f)) { g.beginPath(); g.arc(a * s, b * s, s * .04f, 0, TAU); g.fill() } }
            "pot" -> { g.fillStyle = "#c8693a"; g.beginPath(); g.moveTo(-s * .25f, -s * .05f); g.lineTo(s * .25f, -s * .05f); g.lineTo(s * .18f, s * .35f); g.lineTo(-s * .18f, s * .35f); g.closePath(); g.fill()
                g.fillStyle = "#a9522a"; g.fillRect(-s * .28f, -s * .12f, s * .56f, s * .1f)
                g.fillStyle = "#5cbf4a"; g.beginPath(); g.ellipse(-s * .1f, -s * .25f, s * .12f, s * .06f, -.6, 0, TAU); g.ellipse(s * .1f, -s * .28f, s * .12f, s * .06f, .6, 0, TAU); g.fill() }
        }
        g.restore()
    }

    /** drawMapScene: one chapter page (W x H dp, [pad] dp more above that fades into the page above) */
    fun drawMapScene(g: Ctx, W: Float, H: Float, chapter: Int, pad: Float, sprites: Map<String, Bitmap>) {
        val garden = chapter / 2; val th = THEMES[garden % THEMES.size]; val rnd = mulberry(chapter * 7919 + 13)
        fun <X> pick(arr: List<X>) = arr[floor(rnd() * arr.size).toInt().coerceAtMost(arr.size - 1)]
        val (nodes, path) = mapPoints(chapter); val pts = path.map { floatArrayOf(it[0] / 100 * W, it[1] / 100 * H) }
        val PW = max(30f, min(58f, W * .115f))
        val mid = mixHex(th.lawn[0], th.lawn[1], .5f); val top = if (chapter % 2 == 1) th.lawn[0] else mid; val bot = if (chapter % 2 == 1) mid else th.lawn[1]
        val lg = g.createLinearGradient(0, 0, 0, H); lg.addColorStop(0, top); lg.addColorStop(1, bot); g.fillStyle = lg; g.fillRect(0, 0, W, H)
        if (pad > 0) { g.fillStyle = top; g.fillRect(0, -pad, W, pad) }
        run { val F = H * .14f
            if (chapter % 2 == 1) { val nt = THEMES[(garden + 1) % THEMES.size]; val c = mixHex(th.lawn[0], nt.lawn[1], .5f); val bg = g.createLinearGradient(0, 0, 0, F); bg.addColorStop(0, ra(c, 1f)); bg.addColorStop(1, ra(c, 0f)); g.fillStyle = bg; g.fillRect(0, 0, W, F) }
            else if (chapter > 0) { val pt = THEMES[(garden - 1) % THEMES.size]; val c = mixHex(pt.lawn[0], th.lawn[1], .5f); val bg = g.createLinearGradient(0, H - F, 0, H); bg.addColorStop(0, ra(c, 0f)); bg.addColorStop(1, ra(c, 1f)); g.fillStyle = bg; g.fillRect(0, H - F, W, F) } }
        for (i in 0 until 260) { g.fillStyle = "rgba(${if (rnd() < .5) "255,255,220" else "20,60,20"},${.04 + rnd() * .05})"; g.beginPath(); g.ellipse(rnd() * W, rnd() * H, 6 + rnd() * 22, 3 + rnd() * 9, 0, 0, TAU); g.fill() }
        if (th.water) for (i in 0 until 90) { g.strokeStyle = "rgba(255,255,255,.22)"; g.lineWidth = 1.5f; val x = rnd() * W; val y = rnd() * H; val w = 8 + rnd() * 20; g.beginPath(); g.moveTo(x - w, y); g.quadraticCurveTo(x, y - 3, x + w, y); g.stroke() }
        if (th.extra == "hills") for (k in 0 until 3) { g.fillStyle = "rgba(40,90,30,${.08 + k * .04})"; g.beginPath(); g.moveTo(0, H * (.2f + k * .3f)); var x = 0f; while (x <= W + .01f) { g.quadraticCurveTo(x + W / 12, H * (.12 + k * .3 + rnd() * .06), x + W / 6, H * (.2f + k * .3f)); x += W / 6 }; g.lineTo(W, H * (.3f + k * .3f)); g.lineTo(0, H * (.3f + k * .3f)); g.fill() }
        val segs = ArrayList<Array<FloatArray>>()
        for (i in 0 until pts.size - 1) { val p0 = pts.getOrElse(i - 1) { pts[i] }; val p1 = pts[i]; val p2 = pts[i + 1]; val p3 = pts.getOrElse(i + 2) { p2 }
            segs.add(arrayOf(p1, floatArrayOf(p1[0] + (p2[0] - p0[0]) / 6, p1[1] + (p2[1] - p0[1]) / 6), floatArrayOf(p2[0] - (p3[0] - p1[0]) / 6, p2[1] - (p3[1] - p1[1]) / 6), p2)) }
        val curve = ArrayList<FloatArray>()
        for ((a, b, c, d) in segs) for (k in 0 until 30) { val t = k / 30f; val m = 1 - t
            curve.add(floatArrayOf(m * m * m * a[0] + 3 * m * m * t * b[0] + 3 * m * t * t * c[0] + t * t * t * d[0], m * m * m * a[1] + 3 * m * m * t * b[1] + 3 * m * t * t * c[1] + t * t * t * d[1])) }
        fun trace() { g.beginPath(); g.moveTo(pts[0][0], pts[0][1]); for ((_, b, c, d) in segs) g.bezierCurveTo(b[0], b[1], c[0], c[1], d[0], d[1]) }
        fun nearPath(x: Double, y: Double, dd: Double): Boolean { for (q in curve) if ((q[0] - x).pow(2) + (q[1] - y).pow(2) < dd * dd) return true; return false }
        if (th.extra == "pond" || th.extra == "falls") { var i = 0; var n = 0
            while (i < 200 && n < 3) { i++; val x = rnd() * W; val y = rnd() * H; val r = PW * (.9 + rnd() * .5); if (nearPath(x, y, PW * .5 + r)) continue; n++
                g.fillStyle = if (th.night) "#1d3d5c" else "#5fb8d8"; g.beginPath(); g.ellipse(x, y, r * 1.3, r * .7, 0, 0, TAU); g.fill()
                g.strokeStyle = "rgba(255,255,255,.35)"; g.lineWidth = 2f; g.stroke()
                if (th.night) { g.fillStyle = "rgba(255,250,210,.8)"; g.beginPath(); g.arc(x - r * .3, y - r * .1, r * .18, 0, TAU); g.fill() } } }
        if (th.extra == "falls") for (k in 0 until 2) { val x = W * (.3f + k * .4f); g.fillStyle = "rgba(170,225,250,.55)"; g.fillRect(x - 6, 0, 12, H * .12f); for (j in 0 until 6) { g.fillStyle = "rgba(255,255,255,.7)"; g.fillRect(x - 5 + rnd() * 8, rnd() * H * .12, 2, 8) } }
        th.sky2?.let { NightArt.sky(g, it, W, H, rnd) }
        class D(val x: Double, val y: Double, val r: Double, val kind: String)
        val deco = ArrayList<D>()
        run { var i = 0; while (i < 500 && deco.size < 60) { i++
            val x = rnd() * W; val y = rnd() * H * 1.02 - H * .01; val r = PW * (.32 + rnd() * .36)
            if (nearPath(x, y, PW * .5 + r + PW * .55)) continue
            deco.add(D(x, y, r, if (th.props != null && rnd() < th.pk) "*" + th.props[floor(rnd() * th.props.size).toInt()] else if (rnd() < (if (th.tree != null) .3 else .16)) (th.tree ?: "tree") else "bed")) } }
        val lands = ArrayList<DoubleArray>()
        if (th.big != null) { val spots = ArrayList<DoubleArray>(); for (i in 0 until 260) { val x = W * (.1 + rnd() * .8); val y = H * (.06 + rnd() * .9); var d = 1e9; for (q in curve) d = min(d, hypot(q[0] - x, q[1] - y)); spots.add(doubleArrayOf(d, x, y)) }
            spots.sortByDescending { it[0] }; val got = ArrayList<DoubleArray>()
            for (sp in spots) { val d = sp[0]; val x = sp[1]; val y = sp[2]; if (got.size >= th.bigN) break; if (d < PW * .9 || got.any { hypot(it[0] - x, it[1] - y) < H * .2 }) continue; got.add(doubleArrayOf(x, y)); val gap = d - PW * .5; val r2 = min(PW * .85, gap * .84)
                for (j in deco.indices.reversed()) if (hypot(deco[j].x - x, deco[j].y - y) < r2 + deco[j].r) deco.removeAt(j)
                lands.add(doubleArrayOf(x, y + gap * .92, r2)) } }
        deco.sortBy { it.y }
        fun bush(x: Double, y: Double, r: Double, dark: Boolean) { val bg = g.createRadialGradient(x - r * .3, y - r * .4, 1, x, y, r); bg.addColorStop(0, th.bush?.get(0) ?: if (dark) "#4f9a45" else "#5fb04f"); bg.addColorStop(1, th.bush?.get(1) ?: if (dark) "#1f5a27" else "#2a6e2c"); g.fillStyle = bg; g.beginPath(); g.arc(x, y, r, 0, TAU); g.fill() }
        for (d in deco) {
            g.fillStyle = "rgba(20,50,15,.25)"; g.beginPath(); g.ellipse(d.x + 2, d.y + d.r * .55, d.r * 1.1, d.r * .42, 0, 0, TAU); g.fill()
            if (d.kind.startsWith("*")) { NightArt.prop(g, d.kind.substring(1), d.x, d.y + d.r * .4, d.r); continue }
            when (d.kind) {
                "tree" -> { val h = d.r * 2.6; val w = d.r * .9; val tg = g.createLinearGradient(d.x - w, 0, d.x + w, 0); tg.addColorStop(0, "#2f7a35"); tg.addColorStop(.45, "#4fa04a"); tg.addColorStop(1, "#1f5a27")
                    g.fillStyle = tg; g.beginPath(); g.moveTo(d.x, d.y - h); g.quadraticCurveTo(d.x + w * 1.25, d.y - h * .35, d.x, d.y); g.quadraticCurveTo(d.x - w * 1.25, d.y - h * .35, d.x, d.y - h); g.fill(); continue }
                "round" -> { g.fillStyle = "#6b4a2a"; g.fillRect(d.x - d.r * .12, d.y - d.r * .6, d.r * .24, d.r * .9); for ((a, b, k) in listOf(Triple(0.0, -1.3, 1.0), Triple(-.6, -.9, .75), Triple(.6, -.9, .75))) bush(d.x + a * d.r, d.y + b * d.r, d.r * .8 * k, true); continue }
                "hedge" -> { g.fillStyle = "#2f7a35"; val w = d.r * 2.4; val h = d.r * .9; g.rrect(d.x - w / 2, d.y - h, w, h, h * .4); g.fill(); g.fillStyle = "rgba(255,255,255,.12)"; g.rrect(d.x - w / 2 + 3, d.y - h + 3, w - 6, h * .35, h * .2); g.fill(); continue }
                "topiary" -> { g.fillStyle = "#c99a3a"; g.fillRect(d.x - d.r * .35, d.y - d.r * .2, d.r * .7, d.r * .45); g.fillStyle = "#6b4a2a"; g.fillRect(d.x - 2, d.y - d.r * .9, 4, d.r * .7); bush(d.x, d.y - d.r * 1.15, d.r * .55, true); bush(d.x, d.y - d.r * .5, d.r * .38, true); continue }
            }
            for (b in 0 until 4) { val a = b / 4.0 * TAU + rnd(); bush(d.x + cos(a) * d.r * .45, d.y + sin(a) * d.r * .3, d.r * .62, false) }
            val n = 4 + floor(rnd() * 4).toInt()
            for (f in 0 until n) { val fl = pick(th.beds); val fx = d.x + (rnd() - .5) * d.r * 1.5; val fy = d.y + (rnd() - .65) * d.r * .9; val fs = d.r * (.5 + rnd() * .3); drawMapFlower(g, fl, fx.toFloat(), fy.toFloat(), fs.toFloat(), rnd, sprites) }
        }
        val pc = th.path ?: listOf("#e8a7b3", "#f7cfd5", "#f3bcc5")
        g.lineCap = "round"; g.lineJoin = "round"
        trace(); g.strokeStyle = "rgba(25,60,20,.35)"; g.lineWidth = PW + 16; g.save(); g.translate(0f, 3f); g.stroke(); g.restore()
        trace(); g.strokeStyle = if (th.water) "#5a3d22" else th.edge ?: "#3f8a3a"; g.lineWidth = PW + 12; g.stroke()
        trace(); g.strokeStyle = pc[0]; g.lineWidth = PW + 2; g.stroke()
        trace(); g.strokeStyle = pc[1]; g.lineWidth = PW - 3; g.stroke()
        if (th.water) { trace(); g.strokeStyle = "rgba(90,55,25,.45)"; g.lineWidth = PW - 3; g.setLineDash(floatArrayOf(2f, PW * .28f)); g.stroke() }
        else if (th.mosaic) { var i = 0; while (i < curve.size) { val (x, y) = curve[i].toList(); g.fillStyle = listOf("#ff9b1f", "#ffc531", "#ff6f6f", "#3fa9ff", "#fff")[i % 5]; g.globalAlpha = .55f; g.fillRect(x - 3 + (rnd() - .5) * PW * .6, y - 3 + (rnd() - .5) * PW * .6, 6, 6); i += 2 }; g.globalAlpha = 1f }
        else { trace(); g.strokeStyle = "rgba(255,255,255,.55)"; g.lineWidth = PW * .78f; g.setLineDash(floatArrayOf(PW * .34f, PW * .1f)); g.stroke()
            trace(); g.strokeStyle = pc[2]; g.lineWidth = PW * .5f; g.setLineDash(floatArrayOf(PW * .22f, PW * .22f)); g.stroke() }
        g.setLineDash(floatArrayOf())
        val side = ArrayList<FloatArray>(); val step = PW * .42f; val off = PW / 2 + 9
        var acc = 0f
        for (i in 1 until curve.size) {
            val (x0, y0) = curve[i - 1].toList(); val (x1, y1) = curve[i].toList(); val dl = hypot(x1 - x0, y1 - y0); acc += dl
            if (acc < step || dl == 0f) continue; acc = 0f
            val nx = -(y1 - y0) / dl; val ny = (x1 - x0) / dl
            for (sgn in listOf(1, -1)) { val o = off + rnd() * 5; val x = x1 + nx * o * sgn; val y = y1 + ny * o * sgn
                if (x < -10 || x > W + 10 || y < -10 || y > H + 10) continue
                var ok = true; for (q in curve) if ((q[0] - x).pow(2) + (q[1] - y).pow(2) < (PW / 2 + 5.0).pow(2)) { ok = false; break }
                if (ok) side.add(floatArrayOf(x.toFloat(), y.toFloat())) }
        }
        for (j in side.indices.reversed()) if (lands.any { abs(side[j][0] - it[0]) < it[2] * 1.5 && side[j][1] > it[1] - it[2] * 2.6 && side[j][1] < it[1] + it[2] * .5 }) side.removeAt(j)
        side.sortBy { it[1] }
        for (p in side) bush(p[0].toDouble(), p[1] + 3.0, PW * .2, true)
        for (p in side) { val fl = pick(th.road); val fx = p[0] + (rnd() - .5) * 4; val fs = PW * (.42 + rnd() * .14); drawMapFlower(g, fl, fx.toFloat(), p[1] - 2, fs.toFloat(), rnd, sprites) }
        for (l in lands.sortedBy { it[1] }) { val x = l[0]; val y = l[1]; val q = l[2]; g.fillStyle = "rgba(8,14,40,.28)"; g.beginPath(); g.ellipse(x, y, q * 1.2, q * .28, 0, 0, TAU); g.fill(); NightArt.prop(g, th.big!!, x, y, q) }
        th.arch?.let { arch -> for (k in 0 until 3) { val c = curve[floor((k + .5) / 3 * curve.size).toInt()]; val x = c[0]; val y = c[1]
            g.strokeStyle = "#fff"; g.lineWidth = 4f; g.beginPath(); g.arc(x, y + PW * .2f, PW * .62f, PI.toFloat() * 1.05f, PI.toFloat() * 1.95f); g.stroke()
            for (j in 0 until 9) { val a = PI * (1.05 + j * .1); drawMapFlower(g, if (th.road[0].t == "sprite") th.road[0] else BLOOM(arch, "#fff3", 7), (x + cos(a) * PW * .62).toFloat(), (y + PW * .2 + sin(a) * PW * .62).toFloat(), PW * .26f, rnd, sprites) } } }
        if (th.extra == "glass") { g.strokeStyle = "rgba(255,255,255,.22)"; g.lineWidth = 2f; var x = 0f; while (x < W) { g.beginPath(); g.moveTo(x, 0); g.lineTo(x, H); g.stroke(); x += W / 6 }; var y = 0f; while (y < H) { g.beginPath(); g.moveTo(0, y); g.lineTo(W, y); g.stroke(); y += H / 10 } }
        if (th.extra == "bees") for (i in 0 until 14) { val x = rnd() * W; val y = rnd() * H; g.fillStyle = "#ffc531"; g.beginPath(); g.ellipse(x, y, 5, 3.6, 0, 0, TAU); g.fill(); g.fillStyle = "#3a2a10"; g.fillRect(x - 1, y - 3.5, 2, 7); g.fillStyle = "rgba(255,255,255,.8)"; g.beginPath(); g.ellipse(x - 1, y - 4, 3, 2, -.5, 0, TAU); g.fill() }
        if (th.extra == "dew") for (i in 0 until 60) { g.fillStyle = "rgba(255,255,255,.75)"; g.beginPath(); g.arc(rnd() * W, rnd() * H, 1 + rnd() * 1.8, 0, TAU); g.fill() }
        if (th.extra == "fireflies" || th.night) for (i in 0 until 40) { val x = rnd() * W; val y = rnd() * H; val r = 6 + rnd() * 6; g.fillStyle = g.rg(x, y, r, 0 to "rgba(255,250,170,.9)", 1 to "rgba(255,250,170,0)"); g.beginPath(); g.arc(x, y, r, 0, TAU); g.fill() }
        if (th.night) { g.fillStyle = "rgba(20,30,70,.18)"; g.fillRect(0, 0, W, H) }
        if (th.shade > 0) { g.fillStyle = "rgba(10,40,20,${th.shade})"; g.fillRect(0, 0, W, H) }
    }
}
