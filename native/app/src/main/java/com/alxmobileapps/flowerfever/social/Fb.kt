package com.alxmobileapps.flowerfever.social

import android.app.Activity
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject

/**
 * Firebase, as the current Android app uses it (native.js: FlowerFeverAccount + FlowerFeverSocial). The current app
 * already used the native Firebase SDK, so a player who is signed in stays signed in, with the same Player ID.
 * Documents are read and written as JSON, with the same paths: players/{uid}, profiles/{pid}, lvtop/c{n}, reports/…
 */
object Fb {
    private val auth get() = FirebaseAuth.getInstance()
    private val db get() = FirebaseFirestore.getInstance()
    class User(val uid: String, val name: String, val email: String, val photo: String)
    /** the Google account (not the anonymous user), or null */
    val user: User? get() = auth.currentUser?.takeIf { !it.isAnonymous }?.let { User(it.uid, it.displayName ?: "", it.email ?: "", it.photoUrl?.toString() ?: "") }
    private val listeners = ArrayList<(User?) -> Unit>()
    fun onChange(f: (User?) -> Unit) { listeners.add(f) }
    init { try { FirebaseAuth.getInstance().addAuthStateListener { val u = user; listeners.forEach { f -> try { f(u) } catch (_: Exception) {} } } } catch (_: Exception) {} }

    /** the Firebase user id for social features: anonymous for players who never signed in */
    suspend fun uid(): String? = auth.currentUser?.uid ?: try { auth.signInAnonymously().await().user?.uid } catch (e: Exception) { null }
    private suspend fun needUid() = uid() ?: throw Exception("offline: not signed in")

    // ---------- JSON <-> Firestore ----------
    private fun toMap(o: JSONObject): Map<String, Any?> = o.keys().asSequence().associateWith { k -> toVal(o.opt(k)) }
    private fun toVal(v: Any?): Any? = when (v) { is JSONObject -> toMap(v); is JSONArray -> (0 until v.length()).map { toVal(v.opt(it)) }; JSONObject.NULL -> null; else -> v }
    private fun fromVal(v: Any?): Any? = when (v) { is Map<*, *> -> JSONObject().also { o -> v.forEach { (k, x) -> o.put(k.toString(), fromVal(x) ?: JSONObject.NULL) } }; is List<*> -> JSONArray().also { a -> v.forEach { a.put(fromVal(it) ?: JSONObject.NULL) } }; else -> v }
    private fun fromMap(m: Map<String, Any?>?) = m?.let { fromVal(it) as JSONObject }
    // names from other players: a phone number or a link/email is shown as "Player"
    private fun phoneLike(t: String) = Regex("[0-9OoIl|]{7,}").findAll(t.replace(Regex("[\\s\\-.+()]"), "")).any { it.value.any { c -> c.isDigit() } }
    fun cleanName(d: JSONObject?): JSONObject? { val n = d?.opt("name"); if (n is String && (phoneLike(n) || Regex("https?:|www\\.|\\.com|@", RegexOption.IGNORE_CASE).containsMatchIn(n))) d.put("name", "Player"); return d }

    suspend fun get(ref: String): JSONObject? { needUid(); return cleanName(fromMap(db.document(ref).get().await().data)) }
    suspend fun set(ref: String, data: JSONObject) { needUid(); db.document(ref).set(toMap(data)).await() }
    suspend fun merge(ref: String, data: JSONObject) { needUid(); db.document(ref).set(toMap(data), SetOptions.merge()).await() }
    suspend fun del(ref: String) { needUid(); db.document(ref).delete().await() }
    suspend fun list(ref: String): List<Pair<String, JSONObject>> { needUid(); return db.collection(ref).get().await().documents.mapNotNull { s -> s.data?.let { s.id to cleanName(fromMap(it))!! } } }
    /** the players who played most recently, newest first */
    /** public profiles at or above a Max Level (the Leaderboard: Level 100 and up) */
    suspend fun profilesFrom(lv: Int, n: Long = 500): List<Pair<String, JSONObject>> { needUid(); return db.collection("profiles").whereGreaterThanOrEqualTo("lv", lv).limit(n).get().await().documents.mapNotNull { s -> s.data?.let { s.id to cleanName(fromMap(it))!! } } }
    suspend fun recent(n: Long): List<Pair<String, JSONObject>> { needUid(); return db.collection("profiles").orderBy("at", Query.Direction.DESCENDING).limit(n).get().await().documents.mapNotNull { s -> s.data?.let { s.id to cleanName(fromMap(it))!! } } }
    /** live count of a collection's documents; returns a stop function */
    suspend fun watch(ref: String, cb: (Int) -> Unit): () -> Unit { needUid(); val r: ListenerRegistration = db.collection(ref).addSnapshotListener { s, e -> if (e == null && s != null) cb(s.documents.count { it.data != null }) }; return { r.remove() } }

    // ---------- Google account + cloud save ----------
    /** signs in with Google; an anonymous player keeps the same Firebase user (and Player ID) by adding Google to it */
    suspend fun signIn(act: Activity, webClientId: String): User {
        val req = GetCredentialRequest.Builder().addCredentialOption(GetSignInWithGoogleOption.Builder(webClientId).build()).build()
        val cred = CredentialManager.create(act).getCredential(act, req).credential
        if (cred !is CustomCredential || cred.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) throw Exception("Google sign-in returned no user. Please try again.")
        val fc = GoogleAuthProvider.getCredential(GoogleIdTokenCredential.createFrom(cred.data).idToken, null)
        val cur = auth.currentUser
        val r = if (cur != null && cur.isAnonymous) { try { cur.linkWithCredential(fc).await() } catch (e: FirebaseAuthUserCollisionException) { auth.signInWithCredential(fc).await() } } else auth.signInWithCredential(fc).await()
        if (r.user == null) throw Exception("Google sign-in returned no user. Please try again.")
        return user ?: throw Exception("Google sign-in returned no user. Please try again.")
    }
    fun signOut() { try { auth.signOut() } catch (_: Exception) {} }
    suspend fun saveCloud(data: JSONObject): Boolean { val u = user ?: return false
        return try { db.document("players/${u.uid}").set(mapOf("save" to data.toString(), "updatedAt" to System.currentTimeMillis(), "v" to 1)).await(); true } catch (e: Exception) { false } }
    /** the cloud copy, or null when there is none (a failed read throws: the game must not overwrite the cloud copy) */
    suspend fun loadCloud(): JSONObject? { val u = user ?: return null; val d = db.document("players/${u.uid}").get().await().data ?: return null; val s = d["save"] as? String ?: return null; return JSONObject(s) }
    suspend fun deleteData() { val u = user ?: return; try { db.document("players/${u.uid}").delete().await() } catch (_: Exception) {}; try { auth.currentUser?.delete()?.await() } catch (_: Exception) {} }
}
