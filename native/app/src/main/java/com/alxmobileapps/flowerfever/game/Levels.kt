package com.alxmobileapps.flowerfever.game

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** The 2,000 levels, exported 1:1 from the current game (assets/levels.json), so every level plays the same. */
data class LevelGoal(val kind: String, val n: Int, val color: Int?)
data class Level(
    val number: Int, val colors: List<Int>, val moves: Int, val layout: List<String>,
    val goals: List<LevelGoal>, val stars: List<Int>, val difficulty: String, val reward: Int, val raw: JSONObject,
)

object Levels {
    lateinit var all: List<Level>; private set
    fun load(ctx: Context) {
        if (::all.isInitialized) return
        val arr = JSONArray(ctx.assets.open("levels.json").bufferedReader().use { it.readText() })
        all = (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val goals = o.getJSONArray("goals").let { g -> (0 until g.length()).map { val x = g.getJSONObject(it); LevelGoal(x.getString("k"), x.getInt("n"), if (x.has("c")) x.getInt("c") else null) } }
            Level(
                number = o.getInt("n"),
                colors = o.getJSONArray("colors").let { c -> (0 until c.length()).map { c.getInt(it) } },
                moves = o.getInt("moves"),
                layout = o.getJSONArray("layout").let { l -> (0 until l.length()).map { l.getString(it) } },
                goals = goals,
                stars = o.getJSONArray("stars").let { s -> (0 until s.length()).map { s.getInt(it) } },
                difficulty = o.optString("diff"), reward = o.optInt("reward"), raw = o,
            )
        }
    }
}
