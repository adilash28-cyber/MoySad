package com.adilfarm.app.data.repository

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.adilfarm.app.domain.model.Field
import com.adilfarm.app.domain.model.HarvestSaleRecord
import com.adilfarm.app.domain.model.IrrigationRecord
import com.adilfarm.app.domain.model.OtherExpenseRecord
import com.adilfarm.app.domain.model.PlannerTask
import com.adilfarm.app.domain.model.TreatmentFertilizerRecord
import com.adilfarm.app.domain.model.WorkRecord
import kotlinx.coroutines.tasks.await

/**
 * Репозиторий данных хозяйства в Cloud Firestore.
 * Все данные изолированы по UID пользователя (схема v2.0):
 *   users/{uid}/fields/{fieldId}
 *   users/{uid}/irrigation/{recordId}
 *   users/{uid}/works/{recordId}
 *   users/{uid}/treatments/{recordId}
 *   users/{uid}/other_expenses/{recordId}
 *   users/{uid}/sales/{recordId}
 *   users/{uid}/tasks/{taskId}
 */
class GardenRepository {
    private val firestore: FirebaseFirestore?
        get() = runCatching { FirebaseFirestore.getInstance() }.getOrNull()

    val isCloudAvailable: Boolean
        get() = firestore != null

    private fun userDoc(uid: String) =
        (firestore ?: error("Cloud Firestore не настроен.")).collection("users").document(uid)

    suspend fun getFields(uid: String): Result<List<Field>> = runCatching {
        userDoc(uid).collection("fields")
            .orderBy("createdAt")
            .get()
            .await()
            .documents.mapNotNull { doc ->
                doc.toObject(Field::class.java)?.copy(id = doc.id)
            }
    }

    suspend fun saveField(uid: String, field: Field): Result<Field> = runCatching {
        val fieldsRef = userDoc(uid).collection("fields")
        val docRef = if (field.id.isBlank()) {
            val currentCount = fieldsRef.get().await().size()
            if (currentCount >= Field.MAX_FIELDS_LITE) {
                error("В версии Lite можно создать максимум ${Field.MAX_FIELDS_LITE} участков.")
            }
            fieldsRef.document()
        } else {
            fieldsRef.document(field.id)
        }
        val saved = field.copy(
            id = docRef.id,
            updatedAt = System.currentTimeMillis(),
            schemaVersion = Field.CURRENT_SCHEMA_VERSION
        )
        docRef.set(saved, SetOptions.merge()).await()
        saved
    }

    suspend fun deleteField(uid: String, fieldId: String): Result<Unit> = runCatching {
        userDoc(uid).collection("fields").document(fieldId).delete().await()
    }

    suspend fun saveIrrigation(uid: String, record: IrrigationRecord): Result<Unit> = runCatching {
        userDoc(uid).collection("irrigation").document(record.id).set(record, SetOptions.merge()).await()
    }

    suspend fun saveWork(uid: String, record: WorkRecord): Result<Unit> = runCatching {
        userDoc(uid).collection("works").document(record.id).set(record, SetOptions.merge()).await()
    }

    suspend fun saveTreatment(uid: String, record: TreatmentFertilizerRecord): Result<Unit> = runCatching {
        userDoc(uid).collection("treatments").document(record.id).set(record, SetOptions.merge()).await()
    }

    suspend fun saveOtherExpense(uid: String, record: OtherExpenseRecord): Result<Unit> = runCatching {
        userDoc(uid).collection("other_expenses").document(record.id).set(record, SetOptions.merge()).await()
    }

    suspend fun saveHarvestSale(uid: String, record: HarvestSaleRecord): Result<Unit> = runCatching {
        userDoc(uid).collection("sales").document(record.id).set(record, SetOptions.merge()).await()
    }

    suspend fun saveTask(uid: String, task: PlannerTask): Result<Unit> = runCatching {
        userDoc(uid).collection("tasks").document(task.id).set(task, SetOptions.merge()).await()
    }

    suspend fun deleteDocument(uid: String, collection: String, docId: String): Result<Unit> = runCatching {
        userDoc(uid).collection(collection).document(docId).delete().await()
    }
}
