package com.adilfarm.app.data.repository

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.tasks.await

/**
 * Репозиторий авторизации через Firebase Authentication и Google Sign-In.
 * Подключается после добавления файла app/google-services.json и настройки Web Client ID.
 */
class AuthRepository {
    private val auth: FirebaseAuth?
        get() = runCatching { FirebaseAuth.getInstance() }.getOrNull()

    val currentUser: FirebaseUser?
        get() = auth?.currentUser

    val currentUserId: String?
        get() = currentUser?.uid

    suspend fun signInWithGoogleIdToken(idToken: String): Result<FirebaseUser> {
        val firebaseAuth = auth
            ?: return Result.failure(IllegalStateException("Firebase не настроен. Добавьте google-services.json."))
        return runCatching {
            val credential = GoogleAuthProvider.getCredential(idToken, null)
            val result = firebaseAuth.signInWithCredential(credential).await()
            result.user ?: error("Не удалось получить данные пользователя Google.")
        }
    }

    fun signOut() {
        auth?.signOut()
    }
}
