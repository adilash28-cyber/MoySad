package com.adilfarm.app.data.repository

import com.adilfarm.app.data.local.LocalGardenSnapshot
import com.adilfarm.app.domain.model.FeedRecord
import com.adilfarm.app.domain.model.DiaryNote
import com.adilfarm.app.domain.model.Field
import com.adilfarm.app.domain.model.ProductRecord
import com.adilfarm.app.domain.model.VetRecord
import com.adilfarm.app.domain.model.HarvestSaleRecord
import com.adilfarm.app.domain.model.IrrigationRecord
import com.adilfarm.app.domain.model.OtherExpenseRecord
import com.adilfarm.app.domain.model.PlannerTask
import com.adilfarm.app.domain.model.TreatmentFertilizerRecord
import com.adilfarm.app.domain.model.WorkRecord
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await

/**
 * Репозиторий данных хозяйства в Cloud Firestore.
 * Все данные изолированы по UID пользователя (схема v2.0):
 *   users/{uid} (профиль: uid, createdAt, updatedAt, schemaVersion)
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

    private val allCollections = listOf(
        "fields",
        "irrigation",
        "works",
        "treatments",
        "other_expenses",
        "sales",
        "tasks",
        "feed_records",
        "vet_records",
        "product_records",
        "diary_notes",
        "deleted_records"
    )

    private fun userDoc(uid: String) =
        (firestore ?: error("Cloud Firestore не настроен.")).collection("users").document(uid)

    suspend fun ensureUserProfile(uid: String): Result<Unit> = runCatching {
        val ref = userDoc(uid)
        val snap = ref.get().await()
        val now = System.currentTimeMillis()
        if (!snap.exists()) {
            ref.set(
                mapOf(
                    "uid" to uid,
                    "createdAt" to now,
                    "updatedAt" to now,
                    "schemaVersion" to Field.CURRENT_SCHEMA_VERSION
                ),
                SetOptions.merge()
            ).await()
        } else {
            ref.set(mapOf("updatedAt" to now), SetOptions.merge()).await()
        }
    }

    suspend fun loadAllUserData(uid: String): Result<LocalGardenSnapshot> = runCatching {
        val doc = userDoc(uid)
        val fields = doc.collection("fields").orderBy("createdAt").get().await()
            .documents.mapNotNull { d -> d.toObject(Field::class.java)?.copy(id = d.id) }
        val irrigation = doc.collection("irrigation").get().await()
            .documents.mapNotNull { d -> d.toObject(IrrigationRecord::class.java)?.copy(id = d.id) }
        val works = doc.collection("works").get().await()
            .documents.mapNotNull { d -> d.toObject(WorkRecord::class.java)?.copy(id = d.id) }
        val treatments = doc.collection("treatments").get().await()
            .documents.mapNotNull { d -> d.toObject(TreatmentFertilizerRecord::class.java)?.copy(id = d.id) }
        val otherExpenses = doc.collection("other_expenses").get().await()
            .documents.mapNotNull { d -> d.toObject(OtherExpenseRecord::class.java)?.copy(id = d.id) }
        val sales = doc.collection("sales").get().await()
            .documents.mapNotNull { d -> d.toObject(HarvestSaleRecord::class.java)?.copy(id = d.id) }
        val tasks = doc.collection("tasks").get().await()
            .documents.mapNotNull { d -> d.toObject(PlannerTask::class.java)?.copy(id = d.id) }
        val feedRecords = doc.collection("feed_records").get().await()
            .documents.mapNotNull { d -> d.toObject(FeedRecord::class.java)?.copy(id = d.id) }
        val vetRecords = doc.collection("vet_records").get().await()
            .documents.mapNotNull { d -> d.toObject(VetRecord::class.java)?.copy(id = d.id) }
        val productRecords = doc.collection("product_records").get().await()
            .documents.mapNotNull { d -> d.toObject(ProductRecord::class.java)?.copy(id = d.id) }
        val diaryNotes = doc.collection("diary_notes").get().await()
            .documents.mapNotNull { d -> d.toObject(DiaryNote::class.java)?.copy(id = d.id) }
        val deletedRecords = buildMap<String, Long> {
            doc.collection("deleted_records").get().await().documents.forEach { d ->
                val ts = d.getLong("deletedAt") ?: 0L
                val key = d.getString("key") ?: d.id
                if (key.isNotBlank() && ts > 0L) {
                    put(key, ts)
                }
            }
        }

        LocalGardenSnapshot(
            fields = fields,
            irrigation = irrigation,
            works = works,
            treatments = treatments,
            otherExpenses = otherExpenses,
            harvestSales = sales,
            tasks = tasks,
            feedRecords = feedRecords,
            vetRecords = vetRecords,
            productRecords = productRecords,
            diaryNotes = diaryNotes,
            deletedRecords = deletedRecords
        )
    }

    private fun fieldsIndexDoc(uid: String) =
        userDoc(uid).collection("meta").document("fields_index")

    private fun tombstoneDoc(uid: String, key: String) =
        userDoc(uid).collection("deleted_records").document(key.replace(":", "__"))

    /**
     * Однократная безопасная инициализация индекса объектов для существующих пользователей,
     * чтобы переход с v72 на v73 не позволил создать лишние объекты сверх лимита Lite.
     */
    private suspend fun ensureFieldsIndexInitialized(uid: String) {
        val db = firestore ?: error("Cloud Firestore не настроен.")
        val metaRef = fieldsIndexDoc(uid)
        val existingMeta = metaRef.get().await()
        if (existingMeta.exists() && existingMeta.getBoolean("initialized") == true) return
        val existingIds = userDoc(uid).collection("fields").get().await().documents.map { it.id }.distinct()
        db.runTransaction { tx ->
            val snap = tx.get(metaRef)
            if (!snap.exists() || snap.getBoolean("initialized") != true) {
                tx.set(metaRef, mapOf("ids" to existingIds, "initialized" to true))
            }
        }.await()
    }

    suspend fun saveField(uid: String, field: Field): Result<Field> = runCatching {
        val db = firestore ?: error("Cloud Firestore не настроен.")
        ensureFieldsIndexInitialized(uid)
        val fieldsRef = userDoc(uid).collection("fields")
        val docRef = if (field.id.isBlank()) fieldsRef.document() else fieldsRef.document(field.id)
        val metaRef = fieldsIndexDoc(uid)
        val saved = field.copy(
            id = docRef.id,
            updatedAt = System.currentTimeMillis(),
            schemaVersion = Field.CURRENT_SCHEMA_VERSION
        )
        db.runTransaction { tx ->
            val metaSnap = tx.get(metaRef)
            val docSnap = tx.get(docRef)
            val currentIds = (metaSnap.get("ids") as? List<*>)
                ?.mapNotNull { it as? String }
                ?.toMutableSet()
                ?: mutableSetOf()
            if (!docSnap.exists() && docRef.id !in currentIds && currentIds.size >= Field.MAX_FIELDS_LITE) {
                throw IllegalStateException("В версии Lite можно создать максимум ${Field.MAX_FIELDS_LITE} участков.")
            }
            if (!metaSnap.exists() || metaSnap.getBoolean("initialized") != true) {
                throw IllegalStateException("Индекс объектов ещё не инициализирован. Повторите попытку.")
            }
            currentIds.add(docRef.id)
            tx.set(metaRef, mapOf("ids" to currentIds.toList(), "initialized" to true), SetOptions.merge())
            tx.set(docRef, saved, SetOptions.merge())
        }.await()
        saved
    }

    suspend fun saveDeletionTombstone(uid: String, key: String, deletedAtMs: Long): Result<Unit> = runCatching {
        tombstoneDoc(uid, key).set(
            mapOf("key" to key, "deletedAt" to deletedAtMs),
            SetOptions.merge()
        ).await()
    }

    suspend fun deleteFieldAndRecords(uid: String, fieldId: String, deletedAtMs: Long = System.currentTimeMillis()): Result<Unit> = runCatching {
        val db = firestore ?: error("Cloud Firestore не настроен.")
        ensureFieldsIndexInitialized(uid)
        val doc = userDoc(uid)
        val pairs = mutableListOf<Triple<com.google.firebase.firestore.DocumentReference, com.google.firebase.firestore.DocumentReference, String>>()

        // Сначала собираем все связанные записи и их отметки удаления
        listOf("irrigation", "works", "treatments", "other_expenses", "sales", "tasks", "feed_records", "vet_records", "product_records").forEach { col ->
            val snap = doc.collection(col).whereEqualTo("fieldId", fieldId).get().await()
            snap.documents.forEach { d ->
                val key = "$col:${d.id}"
                pairs.add(Triple(d.reference, tombstoneDoc(uid, key), key))
            }
        }
        // Сам объект тоже удаляется атомарно со своим tombstone
        val fieldKey = "fields:$fieldId"
        pairs.add(Triple(doc.collection("fields").document(fieldId), tombstoneDoc(uid, fieldKey), fieldKey))

        // Firestore ограничивает WriteBatch 500 операциями; используем пакеты до 200 пар (400 операций + обновление индекса)
        val metaRef = fieldsIndexDoc(uid)
        val chunks = pairs.chunked(200)
        chunks.forEachIndexed { idx, chunk ->
            val batch = db.batch()
            chunk.forEach { (docRef, tombRef, key) ->
                batch.set(tombRef, mapOf("key" to key, "deletedAt" to deletedAtMs), SetOptions.merge())
                batch.delete(docRef)
            }
            if (idx == chunks.lastIndex) {
                batch.set(metaRef, mapOf("ids" to FieldValue.arrayRemove(fieldId), "initialized" to true), SetOptions.merge())
            }
            batch.commit().await()
        }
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

    suspend fun saveFeed(uid: String, record: FeedRecord): Result<Unit> = runCatching {
        userDoc(uid).collection("feed_records").document(record.id).set(record, SetOptions.merge()).await()
    }

    suspend fun saveVet(uid: String, record: VetRecord): Result<Unit> = runCatching {
        userDoc(uid).collection("vet_records").document(record.id).set(record, SetOptions.merge()).await()
    }

    suspend fun saveProduct(uid: String, record: ProductRecord): Result<Unit> = runCatching {
        userDoc(uid).collection("product_records").document(record.id).set(record, SetOptions.merge()).await()
    }

    suspend fun saveTask(uid: String, task: PlannerTask): Result<Unit> = runCatching {
        userDoc(uid).collection("tasks").document(task.id).set(task, SetOptions.merge()).await()
    }

    suspend fun saveDiaryNote(uid: String, note: DiaryNote): Result<Unit> = runCatching {
        userDoc(uid).collection("diary_notes").document(note.id).set(note, SetOptions.merge()).await()
    }

    suspend fun deleteDocument(
        uid: String,
        collection: String,
        docId: String,
        deletedAtMs: Long = System.currentTimeMillis()
    ): Result<Unit> = runCatching {
        val db = firestore ?: error("Cloud Firestore не настроен.")
        val docRef = userDoc(uid).collection(collection).document(docId)
        val key = "$collection:$docId"
        val tombRef = tombstoneDoc(uid, key)
        val batch = db.batch()
        batch.set(tombRef, mapOf("key" to key, "deletedAt" to deletedAtMs), SetOptions.merge())
        batch.delete(docRef)
        if (collection == "fields") {
            ensureFieldsIndexInitialized(uid)
            batch.set(fieldsIndexDoc(uid), mapOf("ids" to FieldValue.arrayRemove(docId), "initialized" to true), SetOptions.merge())
        }
        batch.commit().await()
    }

    suspend fun deleteAllUserData(uid: String): Result<Unit> = runCatching {
        val doc = userDoc(uid)
        allCollections.forEach { col ->
            val snap = doc.collection(col).get().await()
            snap.documents.forEach { d -> d.reference.delete().await() }
        }
        fieldsIndexDoc(uid).delete().await()
        doc.delete().await()
    }
}
