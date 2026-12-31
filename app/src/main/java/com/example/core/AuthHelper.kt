package com.example.core

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.auth
import com.google.firebase.auth.userProfileChangeRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private const val AUTH_TAG = "Auth"

suspend fun signInWithEmail(
    email: String,
    password: String
): Result<Unit> {
    return try {
        Firebase.auth.signInWithEmailAndPassword(email.trim(), password).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(AUTH_TAG, "Email Sign-In failed", e)
        Result.failure(Exception(mapFirebaseAuthError(e)))
    }
}

suspend fun signUpWithEmail(
    firstName: String,
    lastName: String,
    email: String,
    password: String
): Result<String> {
    val fullName = listOf(firstName.trim(), lastName.trim())
        .filter { it.isNotEmpty() }
        .joinToString(" ")
    return try {
        val result = Firebase.auth
            .createUserWithEmailAndPassword(email.trim(), password)
            .await()
        val user = result.user
        if (user != null && fullName.isNotEmpty()) {
            val profileUpdates = userProfileChangeRequest {
                displayName = fullName
            }
            user.updateProfile(profileUpdates).await()
            try {
                user.reload().await()
            } catch (reloadErr: CancellationException) {
                throw reloadErr
            } catch (reloadErr: Exception) {
                Log.w(AUTH_TAG, "Profile reload skipped: ${reloadErr.message}")
            }
        }
        Result.success(fullName)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(AUTH_TAG, "Email Sign-Up failed", e)
        Result.failure(Exception(mapFirebaseAuthError(e)))
    }
}

suspend fun sendPasswordReset(email: String): Result<Unit> {
    return try {
        Firebase.auth.sendPasswordResetEmail(email.trim()).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(AUTH_TAG, "Password reset failed", e)
        Result.failure(Exception(mapFirebaseAuthError(e)))
    }
}

fun performSignOut(
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                Firebase.auth.signOut()
            } catch (e: Exception) {
                Log.w(AUTH_TAG, "Sign out encountered an error: ${e.message}")
            } finally {
                onSignOutComplete()
            }
        }
    }
}

private fun mapFirebaseAuthError(error: Exception): String {
    return when (error) {
        is FirebaseAuthInvalidUserException ->
            "No account found with this email address. Please sign up first."
        is FirebaseAuthInvalidCredentialsException ->
            "Incorrect email or password. Please check your details and try again."
        is FirebaseAuthUserCollisionException ->
            "An account with this email already exists. Please sign in instead."
        is FirebaseAuthWeakPasswordException ->
            "Password is too weak. Please use at least 6 characters."
        is FirebaseNetworkException ->
            "Network error. Please check your internet connection and try again."
        else -> {
            val msg = error.localizedMessage.orEmpty()
            when {
                msg.contains("INVALID_LOGIN_CREDENTIALS", ignoreCase = true) ->
                    "Incorrect email or password. Please try again."
                msg.contains("OPERATION_NOT_ALLOWED", ignoreCase = true) ->
                    "Email/Password sign-in is not enabled for this project."
                msg.contains("TOO_MANY_REQUESTS", ignoreCase = true) ->
                    "Too many failed attempts. Please wait a moment and try again."
                else -> msg.ifBlank { "Authentication failed. Please try again." }
            }
        }
    }
}
