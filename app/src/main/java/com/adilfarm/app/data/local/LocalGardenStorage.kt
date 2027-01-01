package com.adilfarm.app.data.local

import android.content.Context
import android.util.AtomicFile
import com.adilfarm.app.domain.model.FarmType
import com.adilfarm.app.domain.model.FeedItem
import com.adilfarm.app.domain.model.FeedRecord
import com.adilfarm.app.domain.model.DiaryNote
import com.adilfarm.app.domain.model.Field
import com.adilfarm.app.domain.model.ProductItem
import com.adilfarm.app.domain.model.ProductRecord
import com.adilfarm.app.domain.model.VetItem
import com.adilfarm.app.domain.model.VetRecord
import com.adilfarm.app.domain.model.HarvestSaleItem
import com.adilfarm.app.domain.model.HarvestSaleRecord
import com.adilfarm.app.domain.model.IrrigationRecord
import com.adilfarm.app.domain.model.OtherExpenseRecord
import com.adilfarm.app.domain.model.PlannerTask
import com.adilfarm.app.domain.model.TreatmentFertilizerRecord
import com.adilfarm.app.domain.model.TreatmentMixItem
import com.adilfarm.app.domain.model.WorkRecord
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class LocalGardenSnapshot(
    val fields: List<Field> = emptyList(),
    val irrigation: List<IrrigationRecord> = emptyList(),
    val works: List<WorkRecord> = emptyList(),
    val treatments: List<TreatmentFertilizerRecord> = emptyList(),
    val otherExpenses: List<OtherExpenseRecord> = emptyList(),
    val harvestSales: List<HarvestSaleRecord> = emptyList(),
    val tasks: List<PlannerTask> = emptyList(),
    val feedRecords: List<FeedRecord> = emptyList(),
    val vetRecords: List<VetRecord> = emptyList(),
    val productRecords: List<ProductRecord> = emptyList(),
    val diaryNotes: List<DiaryNote> = emptyList(),
    val deletedRecords: Map<String, Long> = emptyMap()
)

sealed class LocalLoadResult {
    data class Success(val snapshot: LocalGardenSnapshot) : LocalLoadResult()
    data object Empty : LocalLoadResult()
    data class Corrupted(val cause: Throwable?) : LocalLoadResult()
}

/**
 * Локальное сохранение данных в JSON-файл внутри памяти приложения,
 * чтобы записи не пропадали после перезапуска (до подключения Cloud Firestore).
 */
class LocalGardenStorage(context: Context) {
    private val file = File(context.filesDir, "moysad_local_data_v1.json")
    // Отдельное имя, чтобы не конфликтовать со служебным .bak внутри android.util.AtomicFile
    private val backupFile = File(context.filesDir, "moysad_local_data_v1.backup.json")
    private val atomicFile = AtomicFile(file)

    private fun writePrimaryAtomic(bytes: ByteArray) {
        val out = atomicFile.startWrite()
        try {
            out.write(bytes)
            atomicFile.finishWrite(out)
        } catch (e: Exception) {
            atomicFile.failWrite(out)
            throw e
        }
    }

    @Synchronized
    fun loadResult(): LocalLoadResult {
        val hasPrimary = file.exists() || File(file.path + ".bak").exists()
        val hasBackup = backupFile.exists()
        if (!hasPrimary && !hasBackup) {
            return LocalLoadResult.Empty
        }
        var lastError: Throwable? = null
        if (hasPrimary) {
            runCatching {
                val json = atomicFile.openRead().bufferedReader(Charsets.UTF_8).use { it.readText() }
                parseSnapshotJson(json)
            }.onSuccess {
                return LocalLoadResult.Success(it)
            }.onFailure {
                lastError = it
            }
        }
        if (hasBackup) {
            runCatching {
                val backupBytes = backupFile.readBytes()
                val parsed = parseSnapshotJson(backupBytes.toString(Charsets.UTF_8))
                // Восстанавливаем основной файл сразу, чтобы следующее сохранение не перетёрло рабочую копию повреждённым файлом
                runCatching { writePrimaryAtomic(backupBytes) }
                parsed
            }.onSuccess {
                return LocalLoadResult.Success(it)
            }.onFailure {
                lastError = it
            }
        }
        return LocalLoadResult.Corrupted(lastError)
    }

    @Synchronized
    fun load(): LocalGardenSnapshot = when (val result = loadResult()) {
        is LocalLoadResult.Success -> result.snapshot
        LocalLoadResult.Empty -> LocalGardenSnapshot()
        is LocalLoadResult.Corrupted -> LocalGardenSnapshot()
    }

    /**
     * Полностью удаляет основной локальный файл и все резервные копии
     * (используется при выходе из аккаунта и удалении аккаунта).
     */
    @Synchronized
    fun clear(): Result<Unit> {
        runCatching { atomicFile.delete() }
        val targets = listOf(
            file,
            backupFile,
            File(file.path + ".bak"),
            File(file.parentFile, "${backupFile.name}.tmp")
        )
        val remaining = mutableListOf<String>()
        targets.forEach { target ->
            if (target.exists()) {
                val deleted = runCatching { target.delete() }.getOrDefault(false)
                if (!deleted || target.exists()) {
                    remaining.add(target.name)
                }
            }
        }
        return if (remaining.isEmpty()) {
            Result.success(Unit)
        } else {
            Result.failure(IllegalStateException("Не удалось удалить локальные файлы: ${remaining.joinToString(", ")}"))
        }
    }

    private fun parseSnapshotJson(rawJson: String): LocalGardenSnapshot {
        val root = JSONObject(rawJson)

            val fields = buildList {
                val arr = root.optJSONArray("fields") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        Field(
                            id = o.getString("id"),
                            name = o.getString("name"),
                            areaHectares = if (o.isNull("areaHectares")) null else o.optDouble("areaHectares"),
                            treeCount = if (o.isNull("treeCount")) null else o.optInt("treeCount"),
                            farmType = o.optString("farmType", FarmType.ORCHARD.name),
                            createdAt = o.optLong("createdAt"),
                            updatedAt = o.optLong("updatedAt"),
                            schemaVersion = o.optInt("schemaVersion", Field.CURRENT_SCHEMA_VERSION)
                        )
                    )
                }
            }

            val irrigation = buildList {
                val arr = root.optJSONArray("irrigation") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        IrrigationRecord(
                            id = o.getString("id"),
                            fieldId = o.getString("fieldId"),
                            dateEpochDay = o.optLong("dateEpochDay"),
                            durationHours = o.optInt("durationHours"),
                            durationMinutes = o.optInt("durationMinutes"),
                            updatedAt = o.optLong("updatedAt"),
                            schemaVersion = o.optInt("schemaVersion", 1)
                        )
                    )
                }
            }

            val works = buildList {
                val arr = root.optJSONArray("works") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        WorkRecord(
                            id = o.getString("id"),
                            fieldId = o.getString("fieldId"),
                            workType = o.optString("workType"),
                            dateEpochDay = o.optLong("dateEpochDay"),
                            totalCost = o.optDouble("totalCost", 0.0),
                            note = o.optString("note"),
                            updatedAt = o.optLong("updatedAt"),
                            schemaVersion = o.optInt("schemaVersion", 1)
                        )
                    )
                }
            }

            val treatments = buildList {
                val arr = root.optJSONArray("treatments") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        TreatmentFertilizerRecord(
                            id = o.getString("id"),
                            fieldId = o.getString("fieldId"),
                            type = o.optString("type"),
                            dateEpochDay = o.optLong("dateEpochDay"),
                            productName = o.optString("productName"),
                            quantity = o.optDouble("quantity", 0.0),
                            unit = o.optString("unit"),
                            cost = o.optDouble("cost", 0.0),
                            note = o.optString("note"),
                            updatedAt = o.optLong("updatedAt"),
                            schemaVersion = o.optInt("schemaVersion", 1),
                            items = buildList {
                                val itemsArr = o.optJSONArray("items")
                                if (itemsArr != null) {
                                    for (j in 0 until itemsArr.length()) {
                                        val io = itemsArr.getJSONObject(j)
                                        add(
                                            TreatmentMixItem(
                                                productName = io.optString("productName"),
                                                quantity = io.optDouble("quantity", 0.0),
                                                unit = io.optString("unit"),
                                                cost = io.optDouble("cost", 0.0)
                                            )
                                        )
                                    }
                                }
                            }
                        )
                    )
                }
            }

            val otherExpenses = buildList {
                val arr = root.optJSONArray("otherExpenses") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        OtherExpenseRecord(
                            id = o.getString("id"),
                            fieldId = o.getString("fieldId"),
                            title = o.optString("title"),
                            dateEpochDay = o.optLong("dateEpochDay"),
                            cost = o.optDouble("cost", 0.0),
                            note = o.optString("note"),
                            updatedAt = o.optLong("updatedAt"),
                            schemaVersion = o.optInt("schemaVersion", 1)
                        )
                    )
                }
            }

            val harvestSales = buildList {
                val arr = root.optJSONArray("harvestSales") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        HarvestSaleRecord(
                            id = o.getString("id"),
                            fieldId = o.getString("fieldId"),
                            productName = o.optString("productName"),
                            saleDateEpochDay = o.optLong("saleDateEpochDay"),
                            quantityKg = o.optDouble("quantityKg", 0.0),
                            pricePerKg = o.optDouble("pricePerKg", 0.0),
                            note = o.optString("note"),
                            updatedAt = o.optLong("updatedAt"),
                            schemaVersion = o.optInt("schemaVersion", 1),
                            items = buildList {
                                val itemsArr = o.optJSONArray("items")
                                if (itemsArr != null) {
                                    for (j in 0 until itemsArr.length()) {
                                        val io = itemsArr.getJSONObject(j)
                                        add(
                                            HarvestSaleItem(
                                                productName = io.optString("productName"),
                                                quantityKg = io.optDouble("quantityKg", 0.0),
                                                pricePerKg = io.optDouble("pricePerKg", 0.0)
                                            )
                                        )
                                    }
                                }
                            }
                        )
                    )
                }
            }

            val tasks = buildList {
                val arr = root.optJSONArray("tasks") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        PlannerTask(
                            id = o.getString("id"),
                            title = o.optString("title"),
                            dueDateEpochDay = o.optLong("dueDateEpochDay"),
                            reminderMinutesBefore = if (o.isNull("reminderMinutesBefore")) null else o.optLong("reminderMinutesBefore"),
                            note = o.optString("note"),
                            isCompleted = o.optBoolean("isCompleted", false),
                            recurrenceRule = if (o.isNull("recurrenceRule")) null else o.optString("recurrenceRule"),
                            fieldId = if (o.isNull("fieldId")) null else o.optString("fieldId"),
                            updatedAt = o.optLong("updatedAt"),
                            schemaVersion = o.optInt("schemaVersion", 1)
                        )
                    )
                }
            }

            val feedRecords = buildList {
                val arr = root.optJSONArray("feedRecords") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val items = buildList {
                        val itemsArr = o.optJSONArray("items") ?: JSONArray()
                        for (j in 0 until itemsArr.length()) {
                            val io = itemsArr.getJSONObject(j)
                            add(
                                FeedItem(
                                    feedName = io.optString("feedName"),
                                    quantity = io.optDouble("quantity", 0.0),
                                    unit = io.optString("unit", "KG"),
                                    pricePerUnit = io.optDouble("pricePerUnit", 0.0)
                                )
                            )
                        }
                    }
                    add(
                        FeedRecord(
                            id = o.getString("id"),
                            fieldId = o.getString("fieldId"),
                            dateEpochDay = o.optLong("dateEpochDay"),
                            note = o.optString("note"),
                            updatedAt = o.optLong("updatedAt"),
                            schemaVersion = o.optInt("schemaVersion", 1),
                            items = items
                        )
                    )
                }
            }

            val vetRecords = buildList {
                val arr = root.optJSONArray("vetRecords") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val items = buildList {
                        val itemsArr = o.optJSONArray("items") ?: JSONArray()
                        for (j in 0 until itemsArr.length()) {
                            val io = itemsArr.getJSONObject(j)
                            add(
                                VetItem(
                                    productName = io.optString("productName"),
                                    cost = io.optDouble("cost", 0.0)
                                )
                            )
                        }
                    }
                    add(
                        VetRecord(
                            id = o.getString("id"),
                            fieldId = o.getString("fieldId"),
                            dateEpochDay = o.optLong("dateEpochDay"),
                            note = o.optString("note"),
                            updatedAt = o.optLong("updatedAt"),
                            schemaVersion = o.optInt("schemaVersion", 1),
                            items = items
                        )
                    )
                }
            }

            val productRecords = buildList {
                val arr = root.optJSONArray("productRecords") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val items = buildList {
                        val itemsArr = o.optJSONArray("items") ?: JSONArray()
                        for (j in 0 until itemsArr.length()) {
                            val io = itemsArr.getJSONObject(j)
                            add(
                                ProductItem(
                                    productName = io.optString("productName"),
                                    quantity = io.optDouble("quantity", 0.0),
                                    unit = io.optString("unit", "KG"),
                                    pricePerUnit = io.optDouble("pricePerUnit", 0.0)
                                )
                            )
                        }
                    }
                    add(
                        ProductRecord(
                            id = o.getString("id"),
                            fieldId = o.getString("fieldId"),
                            dateEpochDay = o.optLong("dateEpochDay"),
                            note = o.optString("note"),
                            updatedAt = o.optLong("updatedAt"),
                            schemaVersion = o.optInt("schemaVersion", 1),
                            items = items
                        )
                    )
                }
            }

        val diaryNotes = buildList {
            val arr = root.optJSONArray("diaryNotes") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                add(
                    DiaryNote(
                        id = o.getString("id"),
                        title = o.optString("title"),
                        dateEpochDay = o.optLong("dateEpochDay"),
                        text = o.optString("text"),
                        updatedAt = o.optLong("updatedAt"),
                        schemaVersion = o.optInt("schemaVersion", 1)
                    )
                )
            }
        }

        val deletedRecords = buildMap<String, Long> {
            val obj = root.optJSONObject("deletedRecords")
            if (obj != null) {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val ts = obj.optLong(key, 0L)
                    if (key.isNotBlank() && ts > 0L) {
                        put(key, ts)
                    }
                }
            }
        }

        return LocalGardenSnapshot(
            fields, irrigation, works, treatments, otherExpenses, harvestSales, tasks,
            feedRecords, vetRecords, productRecords, diaryNotes, deletedRecords
        )
    }

    @Synchronized
    fun save(snapshot: LocalGardenSnapshot) {
        val root = JSONObject()
        root.put("schemaVersion", 1)

        root.put("fields", JSONArray().apply {
            snapshot.fields.forEach { f ->
                put(JSONObject().apply {
                    put("id", f.id)
                    put("name", f.name)
                    put("areaHectares", f.areaHectares ?: JSONObject.NULL)
                    put("treeCount", f.treeCount ?: JSONObject.NULL)
                    put("farmType", f.farmType)
                    put("createdAt", f.createdAt)
                    put("updatedAt", f.updatedAt)
                    put("schemaVersion", f.schemaVersion)
                })
            }
        })

        root.put("irrigation", JSONArray().apply {
            snapshot.irrigation.forEach { r ->
                put(JSONObject().apply {
                    put("id", r.id)
                    put("fieldId", r.fieldId)
                    put("dateEpochDay", r.dateEpochDay)
                    put("durationHours", r.durationHours)
                    put("durationMinutes", r.durationMinutes)
                    put("updatedAt", r.updatedAt)
                    put("schemaVersion", r.schemaVersion)
                })
            }
        })

        root.put("works", JSONArray().apply {
            snapshot.works.forEach { r ->
                put(JSONObject().apply {
                    put("id", r.id)
                    put("fieldId", r.fieldId)
                    put("workType", r.workType)
                    put("dateEpochDay", r.dateEpochDay)
                    put("totalCost", r.totalCost)
                    put("note", r.note)
                    put("updatedAt", r.updatedAt)
                    put("schemaVersion", r.schemaVersion)
                })
            }
        })

        root.put("treatments", JSONArray().apply {
            snapshot.treatments.forEach { r ->
                put(JSONObject().apply {
                    put("id", r.id)
                    put("fieldId", r.fieldId)
                    put("type", r.type)
                    put("dateEpochDay", r.dateEpochDay)
                    put("productName", r.productName)
                    put("quantity", r.quantity)
                    put("unit", r.unit)
                    put("cost", r.cost)
                    put("note", r.note)
                    put("updatedAt", r.updatedAt)
                    put("schemaVersion", r.schemaVersion)
                    if (r.items.isNotEmpty()) {
                        put("items", JSONArray().apply {
                            r.items.forEach { itItem ->
                                put(JSONObject().apply {
                                    put("productName", itItem.productName)
                                    put("quantity", itItem.quantity)
                                    put("unit", itItem.unit)
                                    put("cost", itItem.cost)
                                })
                            }
                        })
                    }
                })
            }
        })

        root.put("otherExpenses", JSONArray().apply {
            snapshot.otherExpenses.forEach { r ->
                put(JSONObject().apply {
                    put("id", r.id)
                    put("fieldId", r.fieldId)
                    put("title", r.title)
                    put("dateEpochDay", r.dateEpochDay)
                    put("cost", r.cost)
                    put("note", r.note)
                    put("updatedAt", r.updatedAt)
                    put("schemaVersion", r.schemaVersion)
                })
            }
        })

        root.put("harvestSales", JSONArray().apply {
            snapshot.harvestSales.forEach { r ->
                put(JSONObject().apply {
                    put("id", r.id)
                    put("fieldId", r.fieldId)
                    put("productName", r.productName)
                    put("saleDateEpochDay", r.saleDateEpochDay)
                    put("quantityKg", r.quantityKg)
                    put("pricePerKg", r.pricePerKg)
                    put("note", r.note)
                    put("updatedAt", r.updatedAt)
                    put("schemaVersion", r.schemaVersion)
                    if (r.items.isNotEmpty()) {
                        put("items", JSONArray().apply {
                            r.items.forEach { itItem ->
                                put(JSONObject().apply {
                                    put("productName", itItem.productName)
                                    put("quantityKg", itItem.quantityKg)
                                    put("pricePerKg", itItem.pricePerKg)
                                })
                            }
                        })
                    }
                })
            }
        })

        root.put("tasks", JSONArray().apply {
            snapshot.tasks.forEach { t ->
                put(JSONObject().apply {
                    put("id", t.id)
                    put("title", t.title)
                    put("dueDateEpochDay", t.dueDateEpochDay)
                    put("reminderMinutesBefore", t.reminderMinutesBefore ?: JSONObject.NULL)
                    put("note", t.note)
                    put("isCompleted", t.isCompleted)
                    put("recurrenceRule", t.recurrenceRule ?: JSONObject.NULL)
                    put("fieldId", t.fieldId ?: JSONObject.NULL)
                    put("updatedAt", t.updatedAt)
                    put("schemaVersion", t.schemaVersion)
                })
            }
        })

        root.put("feedRecords", JSONArray().apply {
            snapshot.feedRecords.forEach { r ->
                put(JSONObject().apply {
                    put("id", r.id)
                    put("fieldId", r.fieldId)
                    put("dateEpochDay", r.dateEpochDay)
                    put("note", r.note)
                    put("updatedAt", r.updatedAt)
                    put("schemaVersion", r.schemaVersion)
                    put("items", JSONArray().apply {
                        r.items.forEach { itItem ->
                            put(JSONObject().apply {
                                put("feedName", itItem.feedName)
                                put("quantity", itItem.quantity)
                                put("unit", itItem.unit)
                                put("pricePerUnit", itItem.pricePerUnit)
                            })
                        }
                    })
                })
            }
        })

        root.put("vetRecords", JSONArray().apply {
            snapshot.vetRecords.forEach { r ->
                put(JSONObject().apply {
                    put("id", r.id)
                    put("fieldId", r.fieldId)
                    put("dateEpochDay", r.dateEpochDay)
                    put("note", r.note)
                    put("updatedAt", r.updatedAt)
                    put("schemaVersion", r.schemaVersion)
                    put("items", JSONArray().apply {
                        r.items.forEach { itItem ->
                            put(JSONObject().apply {
                                put("productName", itItem.productName)
                                put("cost", itItem.cost)
                            })
                        }
                    })
                })
            }
        })

        root.put("productRecords", JSONArray().apply {
            snapshot.productRecords.forEach { r ->
                put(JSONObject().apply {
                    put("id", r.id)
                    put("fieldId", r.fieldId)
                    put("dateEpochDay", r.dateEpochDay)
                    put("note", r.note)
                    put("updatedAt", r.updatedAt)
                    put("schemaVersion", r.schemaVersion)
                    put("items", JSONArray().apply {
                        r.items.forEach { itItem ->
                            put(JSONObject().apply {
                                put("productName", itItem.productName)
                                put("quantity", itItem.quantity)
                                put("unit", itItem.unit)
                                put("pricePerUnit", itItem.pricePerUnit)
                            })
                        }
                    })
                })
            }
        })

        root.put("diaryNotes", JSONArray().apply {
            snapshot.diaryNotes.forEach { n ->
                put(JSONObject().apply {
                    put("id", n.id)
                    put("title", n.title)
                    put("dateEpochDay", n.dateEpochDay)
                    put("text", n.text)
                    put("updatedAt", n.updatedAt)
                    put("schemaVersion", n.schemaVersion)
                })
            }
        })

        root.put("deletedRecords", JSONObject().apply {
            snapshot.deletedRecords.forEach { (key, deletedAt) ->
                if (key.isNotBlank() && deletedAt > 0L) {
                    put(key, deletedAt)
                }
            }
        })

        val bytes = root.toString().toByteArray(Charsets.UTF_8)
        if (file.exists() && file.length() > 0L) {
            runCatching {
                val currentBytes = atomicFile.openRead().use { it.readBytes() }
                if (currentBytes.isNotEmpty()) {
                    // Копируем в резервный файл только снимок, полностью прошедший разбор модели данных
                    parseSnapshotJson(currentBytes.toString(Charsets.UTF_8))
                    val bakTmp = File(file.parentFile, "${backupFile.name}.tmp")
                    bakTmp.writeBytes(currentBytes)
                    if (!bakTmp.renameTo(backupFile)) {
                        backupFile.writeBytes(currentBytes)
                        bakTmp.delete()
                    }
                }
            }
        }
        writePrimaryAtomic(bytes)
    }
}
