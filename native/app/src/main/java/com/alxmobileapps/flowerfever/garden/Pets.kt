package com.alxmobileapps.flowerfever.garden

import com.alxmobileapps.flowerfever.ui.Ctx
import kotlin.math.*
import kotlin.random.Random

/** The garden visitors: each kind has its own way of moving, and its 3 painted frames animate it (petLoop). */
class Pets(val g: GardenScreen) {
    private class P(val id: String, val kind: String, val ground: Boolean, var x: Float, var y: Float, val ph: Float) {
        var tx = 0f; var ty = 0f; var dir = 1; var rest = 0f; var fi = Random.nextInt(4); var ft = 0f; var act = ""; var actT = 0f; var hopT = 0f; var visit = false; var moving = false; var fr = 0
        var ox = 0f; var oy = 0f; var rot = 0f; var sx = 1f; var sy = 1f }
    private val list = ArrayList<P>(); private var lastT = 0L; private var lastDraw = 0L
    private val SPEED = mapOf("bee" to .11f, "flutter" to .06f, "dart" to .3f, "hover" to .16f, "walk" to .012f, "glow" to .018f, "bird" to .05f, "hop" to .07f)
    private val FMS = mapOf("bee" to 45f, "flutter" to 85f, "dart" to 35f, "hover" to 30f, "walk" to 130f, "glow" to 380f)
    private val SEQ = intArrayOf(0, 1, 2, 1)
    fun respawn() {
        list.clear()
        for (p in Farm.PETS) repeat(Farm.petCount(g.f, p.k) * (if (p.k == "firefly") 5 else 1)) {
            val ground = p.kind in listOf("walk", "bird", "hop")
            val q = P(p.k, p.kind, ground, 10 + Random.nextFloat() * 80, if (ground) 70 + Random.nextFloat() * 22 else 15 + Random.nextFloat() * 60, Random.nextFloat() * 9); newTarget(q); list.add(q) }
    }
    private fun spots(): List<Pair<Float, Float>> { val out = ArrayList<Pair<Float, Float>>(); val beds = g.f.getJSONArray("beds")
        if (g.view < 0) Farm.BEDS.forEachIndexed { bi, b -> val s = beds.getJSONObject(bi); if (s.optInt("open") == 1) b.cells.forEachIndexed { i, c -> if (Farm.plot(s, i) != null) out.add((c[0] + c[2] / 2) to (c[1] + c[3] * .25f)) } }
        else { val s = beds.getJSONObject(g.view); Farm.BED_CELLS.forEachIndexed { i, c -> if (Farm.plot(s, i) != null) out.add((c[0] + c[2] / 2) to (c[1] + c[3] * .2f)) } }
        return out }
    private fun newTarget(p: P) {
        val sp = spots(); val spot = if (sp.isNotEmpty()) sp[Random.nextInt(sp.size)] else null
        if ((p.kind == "bee" || p.kind == "flutter" || p.kind == "hover") && spot != null && Random.nextFloat() < .8f) { p.tx = spot.first + (Random.nextFloat() - .5f) * 4; p.ty = spot.second + (if (p.kind == "flutter") 0f else -3f); p.visit = true }
        else if (p.ground) { p.tx = 6 + Random.nextFloat() * 88; p.ty = (if (g.view < 0) 62f else 80f) + Random.nextFloat() * (if (g.view < 0) 32f else 14f); p.visit = false }
        else { p.tx = 6 + Random.nextFloat() * 88; p.ty = 8 + Random.nextFloat() * 74; p.visit = false }
    }
    private fun step(t: Long) {
        val dt = min(50f, (t - (if (lastT == 0L) t else lastT)).toFloat()); lastT = t; val tt = t.toFloat()
        for (p in list) {
            p.moving = false
            if (p.rest > 0) p.rest -= dt
            else { val dx = p.tx - p.x; val dy = p.ty - p.y; val dist = hypot(dx, dy)
                if (dist < 1) { val r = Random.nextFloat()
                    p.rest = when { p.kind == "bee" -> 1500 + r * 1500; p.kind == "flutter" -> if (p.visit) 2500 + r * 3000 else 300f; p.kind == "hover" -> 1800 + r * 1200; p.kind == "dart" -> 500 + r * 1100; p.ground -> 1200 + r * 3000; else -> 200f }
                    p.act = if (p.kind == "bird") (if (Random.nextFloat() < .5f) "sing" else "peck") else if (p.kind == "hop") (if (Random.nextFloat() < .5f) "blink" else "ear") else if (p.visit) "sip" else ""; p.actT = 0f
                    newTarget(p) }
                else { val sp = SPEED[p.kind]!! * dt / 10; if (p.kind == "hop") p.hopT += dt
                    p.x += dx / dist * min(sp, dist); p.y += dy / dist * min(sp, dist); p.moving = true; if (abs(dx) > .4f) p.dir = if (dx > 0) 1 else -1 } }
            p.ft += dt
            p.fr = when {
                p.kind == "flutter" && p.rest > 0 && p.visit -> if (sin(tt / 700 + p.ph) > .3f) 2 else 0
                p.kind == "walk" -> { if (p.moving) { if (p.ft > FMS["walk"]!!) { p.ft = 0f; p.fi = (p.fi + 1) % 4 }; SEQ[p.fi] } else p.fr }
                p.kind == "bird" -> { p.actT += dt; if (p.rest > 0 && p.act == "sing" && sin(p.actT / 140) > 0) 1 else if (p.rest > 0 && p.act == "peck" && sin(p.actT / 180) > .6f) 2 else 0 }
                p.kind == "hop" -> { p.actT += dt; if (p.rest > 0 && p.act == "blink" && (p.actT % 2600) < 220) 1 else if (p.rest > 0 && p.act == "ear" && (p.actT % 1800) < 500) 2 else 0 }
                else -> { if (p.ft > FMS[p.kind]!!) { p.ft = 0f; p.fi = (p.fi + 1) % 4 }; SEQ[p.fi] } }
            p.ox = 0f; p.oy = 0f; p.rot = 0f; p.sx = 1f; p.sy = 1f
            when (p.kind) { "bee" -> { p.oy = sin(tt / 160 + p.ph) * .9f; p.ox = if (p.rest > 0) sin(tt / 240 + p.ph) * 1.2f else 0f; p.rot = sin(tt / 300) * 4 }
                "flutter" -> p.oy = if (p.rest > 0 && p.visit) 0f else sin(tt / 220 + p.ph) * 1.8f
                "hover" -> p.oy = sin(tt / 130 + p.ph) * .6f; "dart" -> p.oy = sin(tt / 400 + p.ph) * .5f
                "glow" -> { p.ox = sin(tt / 900 + p.ph) * 2; p.oy = cos(tt / 1100 + p.ph) * 2 }
                "hop" -> if (p.moving) { val h = abs(sin(p.hopT / 170)); p.oy = -h * 3.2f; p.sy = 1 + h * .08f; p.sx = 1 - h * .05f }
                "bird" -> if (p.moving) p.oy = -abs(sin(tt / 110)) * 1.6f }
        }
    }
    fun draw(ctx: Ctx, sw: Float, sh: Float, t: Long, ground: Boolean) {
        if (list.isEmpty()) return
        if (t != lastDraw) { lastDraw = t; step(t) }
        for (p in list) { if (p.ground != ground) continue
            val b = g.img("art/farm_pet_${p.id}_${p.fr}.webp") ?: continue
            val w = sw * Farm.PET_SIZE[p.id]!! / 100 * (if (p.id == "firefly") .6f else 1f); val h = w * b.height / b.width
            ctx.save(); ctx.translate((p.x + p.ox) / 100 * sw, (p.y + p.oy) / 100 * sh); ctx.scale(p.dir * p.sx, p.sy); ctx.rotate(Math.toRadians((p.rot * p.dir).toDouble()).toFloat())
            if (p.kind == "glow" && p.fr != 0) { ctx.shadowColor = "#fff36a"; ctx.shadowBlur = 5f * ctx.scaleNow } else { ctx.shadowColor = "rgba(0,0,0,.25)"; ctx.shadowBlur = 3f * ctx.scaleNow; ctx.shadowOffsetY = 4f * ctx.scaleNow }
            ctx.drawImage(b, -w / 2, -h / 2, w, h); ctx.restore() }
    }
}
