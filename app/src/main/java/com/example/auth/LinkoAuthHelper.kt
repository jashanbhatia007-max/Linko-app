package com.example.auth

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Passwordless Firebase Anonymous Authentication helper.
 * Requires Anonymous sign-in provider to be enabled in the Firebase Console
 * (Authentication -> Sign-in method -> Anonymous).
 */
fun signInAnonymouslyLinko(
    scope: CoroutineScope,
    onAuthSuccess: (String) -> Unit,
    onAuthError: (String) -> Unit
) {
    val existingUid = Firebase.auth.currentUser?.uid
    if (!existingUid.isNullOrBlank()) {
        onAuthSuccess(existingUid)
        return
    }
    scope.launch {
        try {
            val result = Firebase.auth.signInAnonymously().await()
            val uid = result.user?.uid
            if (!uid.isNullOrBlank()) {
                onAuthSuccess(uid)
            } else {
                onAuthError("Anonymous session did not return a user ID.")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("Auth", "Anonymous sign-in failed", e)
            val msg = e.localizedMessage.orEmpty()
            val friendly = if (msg.contains("CONFIGURATION_NOT_FOUND", ignoreCase = true) ||
                msg.contains("OPERATION_NOT_ALLOWED", ignoreCase = true) ||
                msg.contains("admin-restricted-operation", ignoreCase = true)
            ) {
                "Anonymous Auth is not enabled on this Firebase project yet. Enable it in Firebase Console → Authentication → Sign-in method → Anonymous."
            } else {
                msg.ifBlank { "Could not start passwordless session." }
            }
            onAuthError(friendly)
        }
    }
}

fun signOutLinko(
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                Firebase.auth.signOut()
            } catch (e: Exception) {
                Log.w("Auth", "Sign-out failed: ${e.message}")
            } finally {
                onSignOutComplete()
            }
        }
    }
}
