package com.alxmobileapps.flowerfever.game

import android.app.Activity
import android.os.Bundle
import android.widget.TextView

/** Development build only: checks that the level data loads. The real screens are ported step by step. */
class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Levels.load(this)
        val l = Levels.all[88]
        setContentView(TextView(this).apply {
            textSize = 18f; setPadding(40, 120, 40, 40)
            text = "Flower Fever native (dev)\n${Levels.all.size} levels loaded\nLevel ${l.number}: ${l.moves} moves, goals ${l.goals.joinToString { it.kind + " " + it.n }}"
        })
    }
}
