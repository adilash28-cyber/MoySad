package com.moysad.app.data.repository

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.moysad.app.domain.model.Field
import kotlinx.coroutines.tasks.await

/**
 * Репозиторий данных хозяйства в Cloud Firestore.
 * Все данные изолированы по UID пользователя:
 *   users/{uid}/fields/{fieldId}
 *   users/{uid}/fields/{fieldId}/irrigation/{recordId}
 *   users/{uid}/fields/{fieldId}/works/{recordId}
 *   users/{uid}/fields/{fieldId}/treatments/{recordId}
 *   users/{uid}/fields/{fieldId}/harvest/{recordId}
 *   users/{uid}/tasks/{taskId}
 */
class GardenRepository {
    private val firestore: FirebaseFirestore?
        get() = runCatching { FirebaseFirestore.getInstance() }.getOrNull()

    val isCloudAvailable: Boolean
        get() = firestore != null

    suspend fun getFields(uid: String): Result<List<Field>> {
        val db = firestore
            ?: return Result.failure(IllegalStateException("Cloud Firestore не настроен."))
        return runCatching {
            val snapshot = db.collection("users")
                .document(uid)
                .collection("fields")
                .orderBy("createdAt")
                .get()
                .await()
            snapshot.documents.mapNotNull { doc ->
                doc.toObject(Field::class.java)?.copy(id = doc.id)
            }
        }
    }

    suspend fun saveField(uid: String, field: Field): Result<Field> {
        val db = firestore
            ?: return Result.failure(IllegalStateException("Cloud Firestore не настроен."))
        return runCatching {
            val fieldsRef = db.collection("users")
                .document(uid)
                .collection("fields")

            val docRef = if (field.id.isBlank()) {
                val currentCount = fieldsRef.get().await().size()
                if (currentCount >= Field.MAX_FIELDS_LITE) {
                    error("В версии Lite можно создать максимум ${Field.MAX_FIELDS_LITE} участков.")
                }
                fieldsRef.document()
            } else {
                fieldsRef.document(field.id)
            }

            val savedField = field.copy(
                id = docRef.id,
                updatedAt = System.currentTimeMillis(),
                schemaVersion = Field.CURRENT_SCHEMA_VERSION
            )
            docRef.set(savedField, SetOptions.merge()).await()
            savedField
        }
    }

    suspend fun deleteField(uid: String, fieldId: String): Result<Unit> {
        val db = firestore
            ?: return Result.failure(IllegalStateException("Cloud Firestore не настроен."))
        return runCatching {
            db.collection("users")
                .document(uid)
                .collection("fields")
                .document(fieldId)
                .delete()
                .await()
        }
    }
}
