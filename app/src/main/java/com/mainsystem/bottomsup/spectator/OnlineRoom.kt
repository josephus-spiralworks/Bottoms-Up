package com.mainsystem.bottomsup.spectator

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.content.edit
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import java.security.SecureRandom

/**
 * Online spectating through Firebase: the host phone writes the game state to
 * /bottomsup_rooms/<code> in the Realtime Database, and the spectator page on Firebase Hosting
 * (https://<project>.web.app/?r=<code>) streams it. Works on any network, as long as the host and
 * spectators have internet.
 *
 * Security rules (database.rules.json) let only the anonymous user who created a room write to it.
 * Anyone with the code can read it; codes are random and rooms can't be listed.
 */
class OnlineRoom(context: Context) {
    private val prefs = context.getSharedPreferences("online_room", Context.MODE_PRIVATE)
    private val main = Handler(Looper.getMainLooper())
    private val firebase: FirebaseApp? = runCatching {
        FirebaseApp.getApps(context).firstOrNull() ?: FirebaseApp.initializeApp(context)
    }.getOrNull()

    @Volatile private var ref: DatabaseReference? = null
    @Volatile private var latest: String = "{}"
    private var attempt = 0

    /** Spectator link for the current room, or null when no room is open. */
    var url: String? = null
        private set

    val isConfigured get() = firebase?.options?.databaseUrl != null && firebase.options.projectId != null

    /**
     * Opens a room (or reuses the open one) and calls [onResult] on the main thread with the
     * spectator URL, or null if it couldn't be created within [timeoutMs] (offline, rules, etc.).
     */
    fun start(stateJson: String, timeoutMs: Long = 10_000, onResult: (String?) -> Unit) {
        latest = stateJson
        url?.let { push(stateJson); onResult(it); return }
        val app = firebase
        if (app == null || !isConfigured) { onResult(null); return }

        val myAttempt = ++attempt
        var done = false
        fun finish(result: String?) {
            if (done || myAttempt != attempt) return
            done = true
            onResult(result)
        }
        main.postDelayed({ finish(null) }, timeoutMs)

        val auth = FirebaseAuth.getInstance(app)
        val signedIn = auth.currentUser?.let { com.google.android.gms.tasks.Tasks.forResult(it) }
            ?: auth.signInAnonymously().continueWith { it.result.user!! }
        signedIn.addOnSuccessListener { user ->
            if (myAttempt != attempt) return@addOnSuccessListener
            removeStaleRoom()
            val code = newCode()
            val room = FirebaseDatabase.getInstance(app).getReference(ROOT).child(code)
            room.setValue(mapOf("host" to user.uid, "state" to latest, "updatedAt" to ServerValue.TIMESTAMP))
                .addOnSuccessListener {
                    if (myAttempt != attempt || done) { room.removeValue(); return@addOnSuccessListener }
                    ref = room
                    prefs.edit { putString(KEY_LAST_ROOM, code) }
                    url = "https://${app.options.projectId}.web.app/?r=$code"
                    // Pick up any change that happened while the room was being created.
                    push(latest)
                    finish(url)
                }
                .addOnFailureListener { e -> Log.w(TAG, "Couldn't create room", e); finish(null) }
        }.addOnFailureListener { e -> Log.w(TAG, "Anonymous sign-in failed", e); finish(null) }
    }

    /** Sends the latest game state to spectators (no-op when no room is open). */
    fun push(stateJson: String) {
        latest = stateJson
        ref?.updateChildren(mapOf("state" to stateJson, "updatedAt" to ServerValue.TIMESTAMP))
    }

    /** Closes the room; spectators see that sharing has stopped. */
    fun stop() {
        attempt++
        ref?.removeValue()?.addOnSuccessListener { prefs.edit { remove(KEY_LAST_ROOM) } }
        ref = null
        url = null
    }

    /** A room left behind when the app was closed mid-share. */
    private fun removeStaleRoom() {
        val app = firebase ?: return
        val old = prefs.getString(KEY_LAST_ROOM, null) ?: return
        FirebaseDatabase.getInstance(app).getReference(ROOT).child(old).removeValue()
            .addOnCompleteListener { prefs.edit { remove(KEY_LAST_ROOM) } }
    }

    companion object {
        private const val TAG = "OnlineRoom"
        const val ROOT = "bottomsup_rooms"
        private const val KEY_LAST_ROOM = "last_room"
        // No 0/O, 1/I/L, so a code can be read out loud or typed.
        private const val ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
        private val random = SecureRandom()

        fun newCode(length: Int = 8) = buildString { repeat(length) { append(ALPHABET[random.nextInt(ALPHABET.length)]) } }
    }
}
