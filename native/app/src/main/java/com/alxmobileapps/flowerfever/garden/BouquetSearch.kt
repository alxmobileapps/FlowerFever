package com.alxmobileapps.flowerfever.garden

/**
 * "Find a bouquet": who it is for, the occasion, a flower or a colour. Every bouquet has word tags (never shown to the player) in
 * assets/bouquets/bouquets.json; [alias] maps other words people type ("granny", "bday") to those tags. No Android code here.
 */
class BouquetSearch(items: List<Item>, alias: Map<String, List<String>>) {
    class Item(val no: Int, val name: String, val occ: String, val tags: List<String>, flowers: String) {
        val nameW = norm(name).split(" ").toSet()
        val w = (norm(name).split(" ") + norm(occ).split(" ")).filter { it !in STOP }.toSet()
        val f = flowers.split(" ").toSet()
    }
    class Result(val exact: List<Int>, val also: List<Int>)
    private val data = items
    private val words = LinkedHashMap<String, LinkedHashSet<String>>().also { m -> for (b in items) for (t in b.tags) m.getOrPut(t) { LinkedHashSet() }.add(t); for ((w, ts) in alias) m.getOrPut(w) { LinkedHashSet() }.addAll(ts) }
    private val text = LinkedHashSet<String>().also { s -> for (b in items) { s.addAll(b.w); s.addAll(b.f) } }
    private class M(val tags: Map<String, Double>, val lit: List<String>)

    private fun match(t: String, last: Boolean): M {
        val tags = LinkedHashMap<String, Double>(); var lit = listOf(t)
        fun put(w: String, v: Double) { for (g in words[w] ?: emptySet<String>()) if ((tags[g] ?: 0.0) < v) tags[g] = v }
        if (t in words) put(t, 10.0)
        else if (t !in text) {
            val pre = if (last && t.length >= 3) words.keys.filter { it.startsWith(t) } else emptyList()   // still typing
            val ptxt = if (last && t.length >= 3) text.filter { it.startsWith(t) } else emptyList()
            if (pre.isNotEmpty() || ptxt.isNotEmpty()) { pre.forEach { put(it, 8.0) }; lit = ptxt }
            else if (t.length >= 5) { words.keys.filter { it.length >= 4 && oneOff(t, it) }.forEach { put(it, 7.0) }; lit = text.filter { it.length >= 4 && oneOff(t, it) } }   // a typing mistake
        }
        for ((g, v) in tags.toList()) for (r in NEAR[g] ?: emptyList()) if (r !in tags) tags[r] = v * .4
        return M(tags, lit)
    }
    fun find(q: String): Result {
        val tk = tokens(q); if (tk.isEmpty()) return Result(emptyList(), emptyList())
        val ms = tk.mapIndexed { i, t -> match(t, i == tk.size - 1) }
        val sad = ms.any { m -> m.tags.any { (g, v) -> g in SAD && v >= 7 } }
        val exact = ArrayList<Pair<Double, Int>>(); val also = ArrayList<Pair<Double, Int>>()
        for (b in data) { val isSad = b.tags.any { it in SAD }; if (sad && !isSad) continue
            var sc = 0.0; var hit = 0; var named = false
            for (m in ms) { var v = 0.0
                b.tags.forEachIndexed { i, t -> m.tags[t]?.let { v = maxOf(v, it - i * .2) } }
                if (v == 0.0 && ms.size > 1 && "everyone" in b.tags && m.tags.keys.any { it in PEOPLE }) v = 3.0
                for (w in m.lit) { if (w in b.w) { v = maxOf(v, if (w in b.nameW) 9.5 else 8.5); named = true }; if (w in b.f) { v = maxOf(v, 9.0); named = true } }
                if (v > 0) { hit++; sc += v } }
            // flowers for a loss never show up in a happy search
            if (isSad && !sad && !named && ms.none { m -> "prayer" in m.tags || "hospital" in m.tags || "church" in m.tags }) continue
            if (hit > 0) (if (hit == ms.size || sad) exact else also).add(sc to b.no) }
        fun o(a: List<Pair<Double, Int>>) = a.sortedWith(compareByDescending<Pair<Double, Int>> { it.first }.thenBy { it.second }).map { it.second }
        return Result(o(exact), if (exact.size >= 6) emptyList() else o(also).take(9))
    }

    companion object {
        private val PHRASES = listOf("passed away" to "sympathy", "mother in law" to "mom", "father in law" to "dad", "happy mothers day" to "mothersday", "mothers day" to "mothersday", "mother day" to "mothersday", "father day" to "fathersday", "valentine day" to "valentine", "happy fathers day" to "fathersday", "fathers day" to "fathersday", "valentines day" to "valentine", "get well soon" to "getwell", "get well" to "getwell", "thank you" to "thankyou", "good luck" to "goodluck", "new job" to "newjob", "new year" to "newyear", "new home" to "newhome", "new house" to "newhome", "new baby" to "newbaby", "new car" to "newcar", "new beginning" to "newbeginning", "good night" to "goodnight", "good morning" to "goodmorning", "miss you" to "missyou", "missing you" to "missyou", "thinking of you" to "thinkingofyou", "best friend" to "bestfriend", "i love you" to "love", "well done" to "congrats", "cheer up" to "cheerup", "welcome home" to "welcome", "baby shower" to "newbaby", "step mom" to "mom", "step dad" to "dad", "passed the exam" to "exam", "passed exam" to "exam", "in love" to "love", "baby boy" to "newbaby boy", "baby girl" to "newbaby girl")
        private val STOP = "for my a an the to i im want wants wanted give giving gift gifts flower flowers bouquet bouquets her him his she he they them our your you from of and in on at is it who with some something need please day day's one".split(" ").toSet()
        private val NEAR = mapOf("wife" to listOf<String>("partner"), "husband" to listOf<String>("partner"), "girlfriend" to listOf<String>("partner"), "boyfriend" to listOf<String>("partner"), "partner" to listOf<String>("wife", "husband", "girlfriend", "boyfriend"), "grandma" to listOf<String>("elder"), "grandpa" to listOf<String>("elder"), "elder" to listOf<String>("grandma", "grandpa"), "mom" to listOf<String>("parents"), "dad" to listOf<String>("parents"), "parents" to listOf<String>("mom", "dad"), "bestfriend" to listOf<String>("friend"), "friend" to listOf<String>("bestfriend", "classmate"), "coworker" to listOf<String>("boss"), "boss" to listOf<String>("coworker"), "son" to listOf<String>("child"), "daughter" to listOf<String>("child"), "grandchild" to listOf<String>("child"), "nurse" to listOf<String>("doctor"), "doctor" to listOf<String>("nurse"), "newbaby" to listOf<String>("baby"), "baby" to listOf<String>("newbaby"), "proposal" to listOf<String>("engagement"), "engagement" to listOf<String>("proposal"), "memory" to listOf<String>("sympathy"), "surgery" to listOf<String>("getwell"), "hospital" to listOf<String>("getwell"), "bride" to listOf<String>("wedding"), "mothersday" to listOf<String>("mom"), "fathersday" to listOf<String>("dad"), "valentine" to listOf<String>("love"), "golden" to listOf<String>(), "cousin" to listOf<String>("friend", "family"))
        private val PEOPLE = "mom dad grandma grandpa parents wife husband partner girlfriend boyfriend couple sister brother son daughter child grandchild aunt uncle family friend bestfriend neighbor coworker boss teacher student classmate nurse doctor elder crush host".split(" ").toSet()
        private val SAD = setOf("sympathy", "memory")
        fun norm(s: String) = s.lowercase(java.util.Locale.ROOT).replace(Regex("['’]s\\b"), "").replace(Regex("['’]"), "").replace(Regex("[^a-z0-9 ]+"), " ").replace(Regex("\\s+"), " ").trim()
        fun tokens(q: String): List<String> { var s = " " + norm(q) + " "; for ((p, t) in PHRASES) s = s.replace(" $p ", " $t ")
            val a = s.trim().split(" ").filter { it.isNotEmpty() && it !in STOP }.distinct(); return if (a.size > 1) a.filter { it != "happy" } else a }
        /** the same word with one letter wrong, missing, extra or swapped */
        fun oneOff(a: String, b: String): Boolean { if (a == b) return true; if (kotlin.math.abs(a.length - b.length) > 1) return false
            var i = 0; var j = 0; var e = 0
            while (i < a.length && j < b.length) { if (a[i] == b[j]) { i++; j++; continue }; if (++e > 1) return false
                if (i + 1 < a.length && j + 1 < b.length && a[i] == b[j + 1] && a[i + 1] == b[j]) { i += 2; j += 2 } else if (a.length > b.length) i++ else if (a.length < b.length) j++ else { i++; j++ } }
            return e + (a.length - i) + (b.length - j) <= 1 }
    }
}
