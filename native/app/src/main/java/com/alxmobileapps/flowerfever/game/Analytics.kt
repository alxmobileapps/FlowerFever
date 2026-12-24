package com.alxmobileapps.flowerfever.game

import android.content.Context
import android.os.Bundle
import com.google.firebase.analytics.FirebaseAnalytics
import org.json.JSONArray

/** track() of the current game: the same event names to Firebase Analytics, and the last 300 kept on the phone ("petalpop.events") */
class Analytics(ctx: Context, val save: Save) {
    private val fa = try { FirebaseAnalytics.getInstance(ctx) } catch (e: Exception) { null }
    fun track(name: String, params: Map<String, Any?> = emptyMap()) {
        try { val b = Bundle(); for ((k, v) in params) when (v) { null -> {}; is Boolean -> b.putLong(k, if (v) 1 else 0); is Int -> b.putLong(k, v.toLong()); is Long -> b.putLong(k, v); is Number -> b.putDouble(k, v.toDouble()); else -> b.putString(k, v.toString()) }
            fa?.logEvent(name.take(40), b) } catch (_: Exception) {}
        try { val log = try { JSONArray(save.getKv("petalpop.events") ?: "[]") } catch (e: Exception) { JSONArray() }
            log.put(JSONArray().put(System.currentTimeMillis()).put(name).put(org.json.JSONObject(params.filterValues { it != null })))
            val out = JSONArray(); for (i in maxOf(0, log.length() - 300) until log.length()) out.put(log.get(i)); save.setKv("petalpop.events", out.toString()) } catch (_: Exception) {}
    }
}
