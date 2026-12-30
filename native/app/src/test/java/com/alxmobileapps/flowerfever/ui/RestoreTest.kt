package com.alxmobileapps.flowerfever.ui

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Signing in: the account's game comes back whole over a new install; the same account's phone keeps the best of both. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34])
class RestoreTest {
    private val account = JSONObject("""{"pid":"FF96Q77H","nick":"Alex","unlocked":513,"gems":250,"stars":{"0":3,"1":2},"best":{"0":9000},"farm":{"xp":5000,"coins":900},"noAds":false,"savedAt":100,"acctAt":90}""")
    private fun fresh() = JSONObject("""{"pid":"FFNEW001","nick":"Gardener","unlocked":3,"gems":13,"stars":{"0":3,"1":3},"best":{"0":12000},"farm":{"xp":20,"coins":100},"noAds":true,"trained":1,"savedAt":200}""")

    @Test fun newInstallGetsTheAccountWhole() {
        val m = SocialUi.restore(fresh(), account, "uidA")
        assertEquals("FF96Q77H", m.optString("pid")); assertEquals("Alex", m.optString("nick"))
        assertEquals(513, m.optInt("unlocked")); assertEquals(250, m.optInt("gems"))          // the account's diamonds, not the new install's 13
        assertEquals(5000, m.optJSONObject("farm")!!.optInt("xp"))
        assertEquals(2, m.optJSONObject("stars")!!.optInt("1")); assertEquals(9000, m.optInt("best").let { m.optJSONObject("best")!!.optInt("0") })
        assertTrue(m.optBoolean("noAds"))                                                       // a purchase on this phone is kept
        assertTrue(m.optBoolean("trained"))
        assertEquals("uidA", m.optString("acctUid"))
    }
    @Test fun sameAccountPhoneKeepsBestOfBoth() {
        val phone = JSONObject(account.toString()).put("acctUid", "uidA").put("unlocked", 515).put("gems", 260).put("savedAt", 300)
        val m = SocialUi.restore(phone, account, "uidA")
        assertEquals(515, m.optInt("unlocked")); assertEquals(260, m.optInt("gems"))
    }
    @Test fun oldSaveThatWasEverSavedCountsAsThisAccount() {
        val phone = JSONObject(account.toString()).put("unlocked", 520).put("gems", 300).put("savedAt", 300)   // no acctUid, has acctAt
        assertEquals(300, SocialUi.restore(phone, account, "uidA").optInt("gems"))
    }
    @Test fun phoneFurtherAheadIsNeverSetBack() {
        val phone = JSONObject(fresh().toString()).put("unlocked", 600)
        val m = SocialUi.restore(phone, account, "uidA")
        assertEquals(600, m.optInt("unlocked"))
    }
    @Test fun signOutLeavesOnlyPurchasesAndTraining() {
        val m = SocialUi.freshAfterSignOut(JSONObject(account.toString()).put("noAds", true).put("trained", true))
        assertFalse(m.has("pid")); assertFalse(m.has("unlocked")); assertFalse(m.has("gems")); assertFalse(m.has("farm")); assertFalse(m.has("acctAt"))
        assertTrue(m.optBoolean("noAds")); assertTrue(m.optBoolean("trained"))
        // and the next account signed in on this phone gets its own game back, not this one
        val other = JSONObject("""{"pid":"FFOTHER1","unlocked":40,"gems":30,"stars":{"0":1}}""")
        assertEquals("FFOTHER1", SocialUi.restore(m.put("unlocked", 1), other, "uidB").optString("pid"))
    }
    @Test fun emptyAccountTakesThePhoneGame() {
        val m = SocialUi.restore(fresh(), JSONObject("""{"unlocked":1}"""), "uidA")
        assertEquals("FFNEW001", m.optString("pid")); assertEquals(3, m.optInt("unlocked"))
    }
}
