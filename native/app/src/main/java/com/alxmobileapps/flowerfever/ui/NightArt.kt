package com.alxmobileapps.flowerfever.ui

import android.graphics.Bitmap
import kotlin.math.*

/** The night gardens' landmarks and skies on the level map (nightGlow, nightProp, nightSky of the current game). */
object NightArt {
    var frog: Bitmap? = null
    private const val TAUd = PI * 2
    fun glow(g: Ctx, x: Double, y: Double, r: Double, col: String, a: Double = .55) {
        val h = { n: Int -> col.substring(n, n + 2).toInt(16) }; val c = "${h(1)},${h(3)},${h(5)}"
        val q = g.createRadialGradient(x, y, 0, x, y, r); q.addColorStop(0, "rgba($c,$a)"); q.addColorStop(1, "rgba($c,0)"); g.fillStyle = q; g.beginPath(); g.arc(x, y, r, 0, TAU); g.fill()
    }
    fun prop(g: Ctx, k: String, x: Double, y: Double, r: Double) {
        g.save(); g.translate(x, y); g.lineCap = "round"; g.lineJoin = "round"
        fun el(a: Double, b: Double, w: Double, h: Double, c: String, rot: Double = 0.0) { g.fillStyle = c; g.beginPath(); g.ellipse(a * r, b * r, w * r, h * r, rot, 0, TAU); g.fill() }
        fun box(a: Double, b: Double, w: Double, h: Double, c: String, q: Double = .08) { g.fillStyle = c; g.rrect(a * r, b * r, w * r, h * r, q * r); g.fill() }
        fun poly(pts: List<Pair<Double, Double>>, c: String) { g.fillStyle = c; g.beginPath(); pts.forEachIndexed { i, (a, b) -> if (i > 0) g.lineTo(a * r, b * r) else g.moveTo(a * r, b * r) }; g.closePath(); g.fill() }
        fun line(pts: List<Pair<Double, Double>>, c: String, w: Double) { g.strokeStyle = c; g.lineWidth = (w * r).toFloat(); g.beginPath(); pts.forEachIndexed { i, (a, b) -> if (i > 0) g.lineTo(a * r, b * r) else g.moveTo(a * r, b * r) }; g.stroke() }
        fun gl(a: Double, b: Double, R: Double, c: String, o: Double) = glow(g, a * r, b * r, R * r, c, o)
        fun p(a: Double, b: Double) = a to b
        when (k) {
            "comet" -> { val q = g.createLinearGradient(-1.2 * r, 0, 1.7 * r, 0); q.addColorStop(0, "rgba(240,252,255,1)"); q.addColorStop(.35, "rgba(110,200,255,.8)"); q.addColorStop(1, "rgba(190,120,255,0)"); g.fillStyle = q; g.beginPath(); g.moveTo(-1.2 * r, -.55 * r); g.lineTo(1.7 * r, -2.2 * r); g.lineTo(1.9 * r, -1.2 * r); g.lineTo(-1.05 * r, -.25 * r); g.fill(); gl(-1.12, -.4, .9, "#dff6ff", 1.0); el(-1.12, -.4, .26, .26, "#ffffff") }
            "bigstar" -> { gl(0.0, -1.1, 1.7, "#b58cff", .55); gl(0.0, -1.1, .9, "#ffffff", .8); for ((a, b, s) in listOf(Triple(0.0, -1.1, 1.0), Triple(-1.05, -.5, .45), Triple(1.0, -1.75, .4))) { g.fillStyle = "#fffbe0"; g.beginPath(); for (i in 0 until 8) { val q = i / 8.0 * TAUd; val l = (if (i % 2 == 1) .22 else 1.0) * s; g.lineTo((a + sin(q) * l) * r, (b - cos(q) * l) * r) }; g.closePath(); g.fill() } }
            "lamp" -> { gl(0.0, -2.25, 1.7, "#ffc94d", .6); line(listOf(p(0.0, 0.0), p(0.0, -1.9)), "#3a2b22", .16); box(-.28, -.14, .56, .18, "#3a2b22"); poly(listOf(p(-.3, -2.5), p(.3, -2.5), p(.22, -1.85), p(-.22, -1.85)), "#ffdf7a"); poly(listOf(p(-.4, -2.48), p(0.0, -2.85), p(.4, -2.48)), "#3a2b22"); line(listOf(p(0.0, -2.5), p(0.0, -1.86)), "#b5791f", .06) }
            "gate" -> {
                for (s in listOf(-1, 1)) { box(s * 1.05 - .3, -1.9, .6, 1.95, "#b9aa8d"); box(s * 1.05 - .38, -2.05, .76, .22, "#d8caae"); el(s * 1.05, -2.3, .28, .28, "#d8caae"); gl(s * 1.05, -1.25, .75, "#ffc94d", .7); box(s * 1.05 - .12, -1.45, .24, .4, "#ffe08a") }
                g.strokeStyle = "#3b2a3f"; g.lineWidth = (r * .09).toFloat(); g.beginPath(); g.arc(0, -1.75 * r, .76 * r, PI.toFloat(), 0); g.stroke()
                for (s in listOf(-1, 1)) for (i in 0 until 3) line(listOf(p(s * (.7 - i * .17), -.02 - i * .03), p(s * (.7 - i * .17), -1.55 + i * .06)), "#3b2a3f", .07)
                for (i in 0 until 9) { val a = PI + i / 8.0 * PI; el(cos(a) * 1.05, -1.85 + sin(a) * .85, .2, .27, if (i % 2 == 1) "#b58cf2" else "#8f63e6") } }
            "wisteria" -> { line(listOf(p(0.0, 0.0), p(.06, -1.3)), "#6b4a3a", .2); for (i in 0 until 7) { val a = -1 + i / 3.0; el(a * .95, -1.6 - (1 - a * a) * .5, .42, .36, "#4c8a56") }; for (i in 0 until 7) for (j in 0 until 4) el(-.95 + i * .32, -1.35 + j * .2 + (i % 2) * .1, .13 - j * .02, .12, if (j % 2 == 1) "#c3a0f7" else "#9a6fe6") }
            "jar" -> { gl(0.0, -.6, 1.5, "#ffe66b", .6); box(-.42, -1.05, .84, 1.1, "rgba(200,235,255,.45)", .2); box(-.34, -1.22, .68, .2, "#b98b52"); for ((a, b) in listOf(p(-.15, -.5), p(.18, -.75), p(.05, -.28), p(-.2, -.82))) gl(a, b, .28, "#fff59a", 1.0) }
            "fern" -> for (i in 0 until 7) { val a = -1.2 + i * .4; g.strokeStyle = if (i % 2 == 1) "#4fae6a" else "#2f8a55"; g.lineWidth = (r * .13).toFloat(); g.beginPath(); g.moveTo(0, 0); g.quadraticCurveTo(a * .5 * r, -1.1 * r, a * 1.1 * r, (-1 + abs(a) * .5) * r); g.stroke() }
            "frogpad" -> { el(0.0, -.1, 1.35, .62, "#1c5a86"); el(0.0, -.16, 1.3, .56, "#2f86b4"); el(0.0, -.12, .95, .4, "#4fb257"); poly(listOf(p(0.0, -.12), p(.5, .4), p(.86, .1)), "#2f86b4"); frog?.let { im -> if (x > 160) g.scale(-1f, 1f); g.drawImage(im, -.95 * r, -1.55 * r, 1.9 * r, 1.9 * r) } }
            "reeds" -> for (i in 0 until 5) { val a = (i - 2) * .26; val h = 1.5 + (i * 37 % 5) * .16; line(listOf(p(a * .5, 0.0), p(a * 1.3, -h)), "#4f9a58", .08); if (i % 2 == 0) { g.save(); g.translate(a * 1.3 * r, -h * r); g.rotate(a * .4); el(0.0, 0.0, .12, .34, "#8a5326"); g.restore() } }
            "lantern", "lanterntree" -> {
                fun lan(a: Double, b: Double, s: Double) { gl(a, b, s * 2.6, "#ffb33a", .65); el(a, b, s, s * .9, "#ffb52e"); el(a, b, s * .5, s * .9, "#ffe08a"); g.fillStyle = "#b5541c"; g.fillRect((a - s * .4) * r, (b - s * 1.05) * r, s * .8 * r, s * .24 * r); g.fillRect((a - s * .4) * r, (b + s * .82) * r, s * .8 * r, s * .24 * r) }
                if (k == "lantern") { line(listOf(p(-.2, 0.0), p(-.2, -1.9), p(.35, -1.9)), "#6b4a2a", .12); lan(.35, -1.35, .42) }
                else { line(listOf(p(0.0, 0.0), p(0.0, -1.1)), "#7a5230", .3); for ((a, b, s) in listOf(Triple(0.0, -2.0, .8), Triple(-.75, -1.6, .65), Triple(.75, -1.6, .65))) { el(a, b, s, s * .9, "#2f7d45"); el(a - .12, b - .16, s * .7, s * .58, "#4aa257") }
                    for ((a, b) in listOf(p(-.95, -1.85), p(.1, -2.45), p(.95, -1.9), p(.4, -1.75), p(-.4, -2.1))) el(a, b, .15, .15, "#ee3b3b"); lan(-.62, -1.05, .3); lan(.62, -1.02, .3) } }
            "iris" -> { line(listOf(p(0.0, .1), p(0.0, -.9)), "#4f9a58", .12); poly(listOf(p(-.1, 0.0), p(-.5, -.95), p(.05, -.2)), "#4f9a58"); el(-.36, -1.05, .34, .22, "#5a35c9", .5); el(.36, -1.05, .34, .22, "#5a35c9", -.5); el(0.0, -1.4, .28, .42, "#8d6bf2"); el(0.0, -.92, .2, .34, "#6f49dd"); el(0.0, -1.0, .08, .2, "#ffcf3a") }
            "birch" -> { for ((a, h) in listOf(p(-.45, 2.3), p(.25, 2.8), p(.75, 2.0))) { val q = g.createLinearGradient((a - .12) * r, 0, (a + .12) * r, 0); q.addColorStop(0, "#b9c2cc"); q.addColorStop(.4, "#ffffff"); q.addColorStop(1, "#a3adb9"); g.fillStyle = q; g.fillRect((a - .11) * r, -h * r, .22 * r, h * r); for (j in 1 until 6) { g.fillStyle = "#3d4650"; g.fillRect((a + (if (j % 2 == 1) -.11 else .01)) * r, -h * r * j / 6, .1 * r, .055 * r) } }
                for ((a, b, s) in listOf(Triple(-.6, -2.35, .55), Triple(.1, -2.85, .65), Triple(.85, -2.2, .55), Triple(.3, -2.25, .5))) { el(a, b, s, s * .78, "#5fae4e"); el(a - .1, b - .12, s * .65, s * .45, "#93d46a") } }
            "owl" -> { g.strokeStyle = "#7a5230"; g.lineWidth = (.22 * r).toFloat(); g.beginPath(); g.arc(0, -1.15 * r, 1.12 * r, 0, TAU); g.stroke(); for (i in 0 until 12) { val a = i / 12.0 * TAUd; el(cos(a) * 1.14, -1.15 + sin(a) * 1.14, .22, .15, if (i % 3 != 0) "#57a850" else "#ffffff", a) }
                line(listOf(p(-.95, -.6), p(.95, -.6)), "#7a5230", .18); el(0.0, -1.15, .5, .62, "#a5713f"); el(0.0, -1.0, .32, .42, "#ecd2a4"); poly(listOf(p(-.48, -1.5), p(-.42, -2.0), p(-.1, -1.65)), "#8a5a30"); poly(listOf(p(.48, -1.5), p(.42, -2.0), p(.1, -1.65)), "#8a5a30")
                for (s in listOf(-1, 1)) { el(s * .2, -1.45, .2, .2, "#ffd84a"); el(s * .2, -1.45, .1, .11, "#23140a") }; poly(listOf(p(-.07, -1.34), p(.07, -1.34), p(0.0, -1.16)), "#f29a2e") }
            "glowcap" -> { gl(0.0, -1.05, 1.9, "#46f0ff", .5); val q = g.createLinearGradient(0, -1.2 * r, 0, 0); q.addColorStop(0, "#d9fffb"); q.addColorStop(1, "#57c7dc"); g.fillStyle = q; g.beginPath(); g.moveTo(-.16 * r, -1.1 * r); g.quadraticCurveTo(-.1 * r, -.5 * r, -.26 * r, 0); g.lineTo(.26 * r, 0); g.quadraticCurveTo(.1 * r, -.5 * r, .16 * r, -1.1 * r); g.fill()
                el(0.0, -1.12, .8, .2, "#5ff5ec"); g.fillStyle = "#8a56e8"; g.beginPath(); g.ellipse(0, -1.14 * r, .88 * r, .82 * r, 0, PI.toFloat(), 0); g.fill(); g.fillStyle = "#b489ff"; g.beginPath(); g.ellipse(-.12 * r, -1.3 * r, .6 * r, .5 * r, 0, PI.toFloat(), 0); g.fill()
                for ((a, b) in listOf(p(-.45, -1.4), p(.05, -1.68), p(.48, -1.42), p(-.1, -1.3))) el(a, b, .1, .08, "#f0e4ff") }
            "moonpool" -> { el(0.0, -.5, 1.5, .78, "#8fd4f2"); el(0.0, -.5, 1.42, .72, "#123a66"); gl(0.0, -.55, 1.1, "#fff3b0", .45); g.fillStyle = "#fff0a8"; g.beginPath(); g.arc(0, -.55 * r, .5 * r, (.25 * PI).toFloat(), (1.45 * PI).toFloat()); g.quadraticCurveTo(-.2 * r, -.45 * r, .354 * r, -.196 * r); g.fill()
                line(listOf(p(-.9, -.2), p(-.4, -.2)), "rgba(255,255,255,.6)", .05); line(listOf(p(.3, -.05), p(.9, -.05)), "rgba(255,255,255,.6)", .05) }
            "fountain" -> { gl(0.0, -.9, 1.6, "#8fe6ff", .4); el(0.0, -.1, 1.2, .42, "#cfc6b2"); el(0.0, -.22, 1.06, .33, "#58cdf0"); box(-.14, -1.1, .28, .95, "#d8d0bd"); el(0.0, -1.05, .66, .2, "#e6dfce"); el(0.0, -1.1, .56, .13, "#7fdcf5"); box(-.08, -1.75, .16, .65, "#d8d0bd"); el(0.0, -1.72, .3, .1, "#e6dfce")
                for (s in listOf(-1, 1)) { g.strokeStyle = "rgba(200,245,255,.95)"; g.lineWidth = (.08 * r).toFloat(); for (q in listOf(doubleArrayOf(0.0, -2.0, .42, -1.1), doubleArrayOf(.45, -1.1, .9, -.25))) { g.beginPath(); g.moveTo(s * q[0] * r, q[1] * r); g.quadraticCurveTo(s * q[2] * r, (q[1] - .1) * r, s * q[2] * r, q[3] * r); g.stroke() } } }
            "urn" -> { poly(listOf(p(-.22, 0.0), p(.22, 0.0), p(.1, -.28), p(-.1, -.28)), "#cfc6b2"); g.fillStyle = "#e0d8c6"; g.beginPath(); g.ellipse(0, -.72 * r, .48 * r, .5 * r, 0, 0, PI.toFloat()); g.fill(); box(-.55, -.84, 1.1, .16, "#f0eadb")
                for ((a, b) in listOf(p(-.35, -1.05), p(.35, -1.05), p(0.0, -1.25), p(0.0, -.95))) el(a, b, .3, .24, "#3f8f57")
                for ((a, b) in listOf(p(-.3, -1.1), p(.3, -1.12), p(0.0, -1.35))) { for (i in 0 until 5) el(a + cos(i * 1.257) * .13, b + sin(i * 1.257) * .13, .1, .1, "#ffffff"); el(a, b, .06, .06, "#ffd23a") } }
            "candle" -> { gl(0.0, -1.0, 1.5, "#ffb347", .65); el(0.0, 0.0, .55, .16, "#b98b3a"); box(-.24, -.8, .48, .8, "#fff3d6"); poly(listOf(p(0.0, -1.35), p(.12, -1.0), p(0.0, -.82), p(-.12, -1.0)), "#ffcf3a")
                g.strokeStyle = "rgba(255,255,255,.65)"; g.lineWidth = (.07 * r).toFloat(); g.beginPath(); g.moveTo(-.36 * r, 0); g.bezierCurveTo(-.72 * r, -.8 * r, -.36 * r, -1.2 * r, -.42 * r, -1.65 * r); g.moveTo(.36 * r, 0); g.bezierCurveTo(.72 * r, -.8 * r, .36 * r, -1.2 * r, .42 * r, -1.65 * r); g.stroke() }
            "crystal", "crystal2" -> { val c = if (k == "crystal") listOf("#f3d6ff", "#b561f5", "#7a2fd0") else listOf("#dcfbff", "#4fd0f5", "#1c86c9"); gl(0.0, -.9, 1.6, c[1], .5)
                for (q in listOf(doubleArrayOf(-.5, 1.1, .28, -.3), doubleArrayOf(.5, 1.2, .28, .3), doubleArrayOf(0.0, 2.0, .4, 0.0))) { val (a, h, w, t) = q.toList(); g.save(); g.translate(a * r, 0.0); g.rotate(t); poly(listOf(p(-w, 0.0), p(-w, -h * .72), p(0.0, -h), p(0.0, 0.0)), c[0]); poly(listOf(p(0.0, 0.0), p(0.0, -h), p(w, -h * .72), p(w, 0.0)), c[1]); poly(listOf(p(w * .4, 0.0), p(w * .4, -h * .85), p(w, -h * .72), p(w, 0.0)), c[2]); g.restore() } }
            "snowpine" -> { box(-.12, -.4, .24, .45, "#6b4a3a"); for (i in 0 until 3) { val b = -.3 - i * .65; val w = .95 - i * .24; poly(listOf(p(-w, b), p(0.0, b - 1.05), p(w, b)), "#3f7f9a"); poly(listOf(p(-w * .75, b - .22), p(0.0, b - 1.05), p(w * .75, b - .22), p(w * .35, b - .34), p(0.0, b - .18), p(-w * .35, b - .34)), "#ffffff") } }
            "manor" -> { gl(0.0, -.9, 2.0, "#ffb84a", .35); box(-1.15, -1.15, 2.3, 1.2, "#8d7590"); box(-.42, -1.6, .84, 1.65, "#a58aa8"); poly(listOf(p(-1.3, -1.12), p(-.75, -1.75), p(-.35, -1.12)), "#2f2748"); poly(listOf(p(.35, -1.12), p(.75, -1.75), p(1.3, -1.12)), "#2f2748"); poly(listOf(p(-.58, -1.55), p(0.0, -2.5), p(.58, -1.55)), "#3b3159"); box(.85, -2.15, .4, 1.2, "#8d7590"); poly(listOf(p(.75, -2.1), p(1.05, -2.75), p(1.35, -2.1)), "#2f2748")
                for ((a, b) in listOf(p(-.95, -.8), p(-.65, -.8), p(.5, -.8), p(.8, -.8), p(-.14, -1.45), p(.93, -1.85))) box(a, b, .24, .36, "#ffd76a", .06); box(-.17, -.58, .34, .6, "#5a2f2a", .14) }
            "queen" -> { gl(0.0, -.8, 1.5, "#fff6cf", .4); line(listOf(p(0.0, .1), p(0.0, -.5)), "#4a9a5a", .18); for (l in 0 until 2) for (i in 0 until 12) { val a = i / 12.0 * TAUd + l * .26; val L = if (l == 1) .62 else .95; g.save(); g.translate(0.0, -.85 * r); g.rotate(a); poly(listOf(p(0.0, -.11), p(L * .6, -.12), p(L, 0.0), p(L * .6, .12), p(0.0, .11)), if (l == 1) "#ffffff" else "#e9ecff"); g.restore() }
                el(0.0, -.85, .27, .27, "#ffd84a"); el(0.0, -.85, .13, .13, "#fff4b0") }
            "palace" -> { gl(0.0, -1.7, 1.7, "#fff2c0", .5); el(0.0, -1.75, 1.05, 1.05, "#fff6d8"); el(-.35, -2.1, .16, .13, "#ecdcae"); el(.45, -2.2, .12, .1, "#ecdcae"); box(-1.25, -.95, 2.5, 1.0, "#fff3dc")
                for (s in listOf(-1.12, -.62, .62, 1.12)) { val h = if (abs(s) > 1) 1.45 else 1.2; box(s - .14, -h, .28, h, "#fffaf0", .04); poly(listOf(p(s - .2, -h), p(s, -h - .5), p(s + .2, -h)), "#3d62d8") }
                box(-.46, -1.35, .92, 1.4, "#fffaf0"); g.fillStyle = "#3d62d8"; g.beginPath(); g.ellipse(0, -1.33 * r, .5 * r, .62 * r, 0, PI.toFloat(), 0); g.fill(); line(listOf(p(0.0, -1.95), p(0.0, -2.25)), "#f0c24a", .07); box(-.2, -.72, .4, .76, "#ffcf5a", .2)
                for ((a, b) in listOf(p(-.98, -.6), p(.78, -.6))) box(a, b, .2, .34, "#ffcf5a", .1) }
        }
        g.restore()
    }
    fun sky(g: Ctx, kind: String, W: Float, H: Float, rnd: () -> Double) {
        fun star(x: Double, y: Double, s: Double, a: Double) { g.fillStyle = "rgba(255,255,235,$a)"; g.beginPath(); for (i in 0 until 8) { val q = i / 8.0 * TAUd; val l = if (i % 2 == 1) s * .3 else s; g.lineTo(x + cos(q) * l, y + sin(q) * l) }; g.fill() }
        if (kind == "stars" || kind == "milkyway" || kind == "comet") for (i in 0 until (if (kind == "milkyway") 130 else 60)) star(rnd() * W, rnd() * H, 1.4 + rnd() * 3.4, .35 + rnd() * .5)
        if (kind == "milkyway") for (i in 0 until 46) { val u = i / 46.0; glow(g, W * (1.05 - u * 1.1) + (rnd() - .5) * 50, H * u + (rnd() - .5) * 40, 34 + rnd() * 34, listOf("#b58cff", "#7fb0ff", "#ff9fe0")[i % 3], .2) }
        if (kind == "comet") for ((x, y) in listOf(.2 to .2, .3 to .56, .18 to .9)) { val a = W * x; val b = H * y; val q = g.createLinearGradient(a, b, a + W * .62, b - H * .1); q.addColorStop(0, "rgba(235,250,255,.95)"); q.addColorStop(.3, "rgba(120,200,255,.55)"); q.addColorStop(1, "rgba(180,120,255,0)"); g.fillStyle = q
            g.beginPath(); g.moveTo(a, b - 4); g.lineTo(a + W * .62, b - H * .1 - 14); g.lineTo(a + W * .62, b - H * .1 + 14); g.lineTo(a, b + 4); g.fill(); glow(g, a, b, 20.0, "#dff6ff", .95); g.fillStyle = "#fff"; g.beginPath(); g.arc(a, b, 5, 0, TAU); g.fill() }
        if (kind == "aurora") for (k in 0 until 5) { val y0 = H * (.06 + k * .2); val c = listOf("90,255,170", "200,110,255", "90,230,255")[k % 3]; var x = 0.0
            while (x < W) { val y = y0 + sin(x / W * 7 + k * 1.7) * H * .045; val h = H * .1; val q = g.createLinearGradient(0, y, 0, y + h); q.addColorStop(0, "rgba($c,0)"); q.addColorStop(.75, "rgba($c,.42)"); q.addColorStop(1, "rgba($c,0)"); g.fillStyle = q; g.fillRect(x, y, 4.5, h); x += 4 } }
        if (kind == "mist") for (i in 0 until 26) { g.save(); g.translate(rnd() * W, rnd() * H); g.scale(3.2f, 1f); glow(g, 0.0, 0.0, 26 + rnd() * 18, "#cfd8ff", .22); g.restore() }
        if (kind == "beams") for (k in 0 until 5) { val x = W * (.1 + k * .22); g.fillStyle = "rgba(215,240,255,.1)"; g.beginPath(); g.moveTo(x, 0); g.lineTo(x + 26, 0); g.lineTo(x - W * .25 + 40, H); g.lineTo(x - W * .25 - 30, H); g.fill() }
        if (kind == "snow") for (i in 0 until 150) { g.fillStyle = "rgba(255,255,255,${.5 + rnd() * .5})"; g.beginPath(); g.arc(rnd() * W, rnd() * H, 1 + rnd() * 2.2, 0, TAU); g.fill() }
        if (kind == "fireflies") for (i in 0 until 70) { val x = rnd() * W; val y = rnd() * H; glow(g, x, y, 7 + rnd() * 9, "#fff07a", .9) }
    }
}
