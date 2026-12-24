package com.kopanathi.fitx.data

import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.MemoryCacheSettings
import com.google.firebase.firestore.Source
import com.kopanathi.fitx.BuildConfig
import com.kopanathi.fitx.core.Json
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

data class Account(val id: String, val email: String, val name: String, val google: Boolean)

enum class SyncState { OFF, WAITING, DONE, OFFLINE }

class CloudError(message: String, val needsPassword: Boolean = false) : Exception(message)

/** Sign-in and backup. The app also works fully without it. */
class Cloud(
    private val app: Context,
    private val docs: Docs,
    private val store: Store,
    private val scope: CoroutineScope
) {
    private val auth: FirebaseAuth? = runCatching {
        FirebaseApp.initializeApp(app)
        FirebaseAuth.getInstance()
    }.getOrNull()

    // FitX keeps its own copy of everything on the phone, so Firestore does not need a second one
    private val db: FirebaseFirestore? = runCatching {
        FirebaseFirestore.getInstance().apply {
            firestoreSettings = FirebaseFirestoreSettings.Builder().setLocalCacheSettings(
                MemoryCacheSettings.newBuilder().build()
            ).build()
        }
    }.getOrNull()

    init {
        if (BuildConfig.FIREBASE_EMULATOR) {
            auth?.useEmulator("10.0.2.2", 9099)
            db?.useEmulator("10.0.2.2", 8080)
        }
    }

    private val _account = MutableStateFlow(auth?.currentUser?.let(::of))
    val account: StateFlow<Account?> = _account.asStateFlow()
    private val _sync = MutableStateFlow(SyncState.OFF)
    val sync: StateFlow<SyncState> = _sync.asStateFlow()
    val available get() = auth != null
    val googleReady get() = auth != null && BuildConfig.GOOGLE_WEB_CLIENT_ID.isNotBlank()
    private val lock = Mutex()
    private var job: Job? = null

    private fun of(u: FirebaseUser) = Account(
        u.uid,
        u.email ?: "",
        u.displayName ?: "",
        u.providerData.any {
            it.providerId == GoogleAuthProvider.PROVIDER_ID
        }
    )

    val owner get() = auth?.currentUser?.uid ?: Store.LOCAL

    suspend fun signUp(name: String, email: String, password: String) = guard {
        val r = auth!!.createUserWithEmailAndPassword(email.trim(), password).await()
        r.user?.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(name.trim()).build())?.await()
        entered(new = true)
    }

    suspend fun signIn(email: String, password: String) = guard {
        auth!!.signInWithEmailAndPassword(email.trim(), password).await()
        entered(new = false)
    }

    suspend fun resetPassword(email: String) = guard {
        auth!!.sendPasswordResetEmail(email.trim()).await()
        Unit
    }

    private suspend fun googleToken(activity: Context): String {
        val option = GetSignInWithGoogleOption.Builder(BuildConfig.GOOGLE_WEB_CLIENT_ID).build()
        val c = CredentialManager.create(
            activity
        ).getCredential(activity, GetCredentialRequest.Builder().addCredentialOption(option).build()).credential
        if (c is CustomCredential &&
            c.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) return GoogleIdTokenCredential.createFrom(
            c.data
        ).idToken
        throw CloudError("Google did not return an account. Please try again.")
    }

    suspend fun google(activity: Context) = guard {
        val r = auth!!.signInWithCredential(GoogleAuthProvider.getCredential(googleToken(activity), null)).await()
        entered(new = r.additionalUserInfo?.isNewUser == true)
    }

    private suspend fun entered(new: Boolean) {
        val u = auth!!.currentUser!!
        if (!new && withTimeoutOrNull(WAIT) { runCatching { pull(u.uid) }.isSuccess } != true) {
            auth.signOut()
            throw CloudError("Your saved data could not be loaded. Check your internet and try again.")
        }
        _account.value = of(u)
        store.adopt(Store.LOCAL, u.uid)
        store.load(u.uid)
        soon()
    }

    suspend fun signOut() {
        job?.cancel()
        withTimeoutOrNull(WAIT) { runCatching { push() } }
        auth?.signOut()
        runCatching { CredentialManager.create(app).clearCredentialState(ClearCredentialStateRequest()) }
        _account.value = null
        _sync.value = SyncState.OFF
        store.load(Store.LOCAL)
    }

    /** Deletes the cloud copy, the account and everything on this phone. */
    suspend fun deleteAccount(activity: Context, password: String?) = guard {
        val u = auth!!.currentUser ?: throw CloudError("You are not signed in.")
        val proof = when {
            password != null && u.email != null -> EmailAuthProvider.getCredential(u.email!!, password)
            _account.value?.google == true -> GoogleAuthProvider.getCredential(googleToken(activity), null)
            else -> throw CloudError("Enter your password to delete the account.", needsPassword = true)
        }
        u.reauthenticate(proof).await()
        job?.cancel()
        val col = db!!.collection("users").document(u.uid).collection("docs")
        while (true) {
            val page = col.limit(300).get(Source.SERVER).await()
            if (page.isEmpty) break
            val b = db.batch()
            page.documents.forEach { b.delete(it.reference) }
            b.commit().await()
        }
        val id = u.uid
        u.delete().await()
        store.wipe(id)
        _account.value = null
        _sync.value = SyncState.OFF
        store.load(Store.LOCAL)
    }

    /** Waits a moment, so several quick changes go up together. Without internet it keeps trying, less and less often. */
    fun soon() {
        if (auth?.currentUser == null) return
        job?.cancel()
        job = scope.launch {
            _sync.value = SyncState.WAITING
            delay(1500)
            var wait = 15_000L
            while (true) {
                val ok = withTimeoutOrNull(WAIT * 2) {
                    runCatching {
                        push()
                        val id = owner
                        if (pull(id)) store.load(id)
                    }.isSuccess
                } == true
                ensureActive()
                _sync.value = if (ok) SyncState.DONE else SyncState.OFFLINE
                if (ok) break
                delay(wait)
                wait = minOf(wait * 2, 300_000L)
            }
        }
    }

    /** Called when the app comes back to the screen. */
    fun wake() {
        if (_sync.value == SyncState.OFFLINE) soon()
    }

    private suspend fun push() = lock.withLock {
        val id = auth?.currentUser?.uid ?: return@withLock
        val d = db ?: return@withLock
        for (part in docs.dirty(id).filter { it.kind !in Store.LOCAL_ONLY }.chunked(300)) {
            val b = d.batch()
            part.forEach {
                b.set(
                    d.collection("users").document(id).collection("docs").document("${it.kind}_${it.id}"),
                    mapOf("kind" to it.kind, "id" to it.id, "json" to it.json, "updatedAt" to it.updatedAt)
                )
            }
            b.commit().await()
            part.forEach { docs.clean(id, it.kind, it.id, it.updatedAt) }
        }
    }

    /** Brings down anything newer than what is on this phone. Returns true when something changed. */
    private suspend fun pull(id: String): Boolean = lock.withLock {
        val d = db ?: return@withLock false
        var changed = false
        val snap = d.collection("users").document(id).collection("docs").get(Source.SERVER).await()
        for (x in snap.documents) {
            val kind = x.getString("kind") ?: continue
            val key = x.getString("id") ?: continue
            val json = x.getString("json") ?: continue
            val at = x.getLong("updatedAt") ?: continue
            if (runCatching { Json.read(json) }.isFailure) continue
            val mine = docs.one(id, kind, key)
            if (mine == null || mine.updatedAt < at) {
                docs.put(Doc(id, kind, key, json, at, dirty = false))
                changed = true
            }
        }
        changed
    }

    private companion object {
        const val WAIT = 12_000L
    }

    private suspend fun <T> guard(f: suspend () -> T): T {
        if (auth == null) throw CloudError("Accounts are not available on this phone. You can use FitX without one.")
        try {
            return f()
        } catch (
            e: CloudError
        ) {
            throw e
        } catch (
            e: kotlinx.coroutines.CancellationException
        ) {
            throw e
        } catch (
            e: androidx.credentials.exceptions.GetCredentialCancellationException
        ) {
            throw CloudError("")
        } catch (
            e: androidx.credentials.exceptions.GetCredentialException
        ) {
            throw CloudError("Google sign-in could not start. Check that a Google account is on this phone.")
        } catch (
            e: FirebaseNetworkException
        ) {
            throw CloudError("No internet connection. Please try again.")
        } catch (
            e: FirebaseTooManyRequestsException
        ) {
            throw CloudError("Too many tries. Please wait a few minutes.")
        } catch (
            e: FirebaseAuthRecentLoginRequiredException
        ) {
            throw CloudError("Please enter your password again.", needsPassword = true)
        } catch (
            e: FirebaseAuthException
        ) {
            throw CloudError(
                when (e.errorCode) {
                    "ERROR_EMAIL_ALREADY_IN_USE" -> "This email already has an account. Sign in instead."
                    "ERROR_INVALID_EMAIL" -> "That email address doesn't look right."
                    "ERROR_WEAK_PASSWORD" -> "Use at least 6 characters for your password."
                    "ERROR_WRONG_PASSWORD", "ERROR_INVALID_CREDENTIAL", "ERROR_USER_NOT_FOUND", "ERROR_INVALID_LOGIN_CREDENTIALS" -> "The email or password is not right."
                    "ERROR_USER_DISABLED" -> "This account has been turned off."
                    "ERROR_OPERATION_NOT_ALLOWED" -> "Email sign-in is not switched on in Firebase yet."
                    else -> "Sign-in failed. Please try again."
                }
            )
        } catch (
            e: Exception
        ) {
            throw CloudError(
                if (e.message?.contains(
                        "CONFIGURATION_NOT_FOUND"
                    ) == true
                ) "Email sign-in is not switched on in Firebase yet." else "Something went wrong. Please try again."
            )
        }
    }
}
