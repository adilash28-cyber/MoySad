package com.adilfarm.app.ui.export

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.adilfarm.app.domain.model.MeasurementUnit
import com.adilfarm.app.domain.model.TreatmentFertilizerType
import com.adilfarm.app.ui.viewmodel.GardenUiState
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.math.BigDecimal
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Экспорт полного годового отчёта ADIL FARM (Agro Manager) в Excel (.xlsx) и PDF (.pdf).
 * Все записи отсортированы хронологически от 1 января к 31 декабря.
 * Без символов валюты и без сложения кг урожая между разными культурами.
 */
object ReportExporter {

    private val ruLocale = Locale("ru", "RU")
    private val dateFmt = DateTimeFormatter.ofPattern("dd.MM.yyyy", ruLocale)
    private val monthNames = listOf(
        "Январь", "Февраль", "Март", "Апрель", "Май", "Июнь",
        "Июль", "Август", "Сентябрь", "Октябрь", "Ноябрь", "Декабрь"
    )

    private data class ExportData(
        val year: Int,
        val scopeLabel: String,
        val fileBaseName: String,
        val irrigation: List<com.adilfarm.app.domain.model.IrrigationRecord>,
        val works: List<com.adilfarm.app.domain.model.WorkRecord>,
        val treatments: List<com.adilfarm.app.domain.model.TreatmentFertilizerRecord>,
        val otherExpenses: List<com.adilfarm.app.domain.model.OtherExpenseRecord>,
        val harvest: List<com.adilfarm.app.domain.model.HarvestSaleRecord>,
        val fieldNames: Map<String, String>
    )

    private fun prepareData(uiState: GardenUiState, year: Int, fieldId: String?): ExportData {
        val today = LocalDate.now()
        val start = LocalDate.of(year, 1, 1).toEpochDay()
        val end = if (year == today.year) today.toEpochDay() else LocalDate.of(year, 12, 31).toEpochDay()
        val fieldNames = uiState.fields.associate { it.id to it.name }
        val scopeLabel = if (fieldId == null) "Все участки" else (fieldNames[fieldId] ?: "Участок")
        val safeScope = if (fieldId == null) "Vse_uchastki" else scopeLabel
            .replace(Regex("[^A-Za-zА-Яа-я0-9]+"), "_")
            .trim('_')
            .ifBlank { "Uchastok" }

        return ExportData(
            year = year,
            scopeLabel = scopeLabel,
            fileBaseName = "ADIL_FARM_${year}_${safeScope}",
            irrigation = uiState.irrigationRecords
                .filter { (fieldId == null || it.fieldId == fieldId) && it.dateEpochDay in start..end }
                .sortedBy { it.dateEpochDay },
            works = uiState.workRecords
                .filter { (fieldId == null || it.fieldId == fieldId) && it.dateEpochDay in start..end }
                .sortedBy { it.dateEpochDay },
            treatments = uiState.treatmentRecords
                .filter { (fieldId == null || it.fieldId == fieldId) && it.dateEpochDay in start..end }
                .sortedBy { it.dateEpochDay },
            otherExpenses = uiState.otherExpenseRecords
                .filter { (fieldId == null || it.fieldId == fieldId) && it.dateEpochDay in start..end }
                .sortedBy { it.dateEpochDay },
            harvest = uiState.harvestRecords
                .filter { (fieldId == null || it.fieldId == fieldId) && it.saleDateEpochDay in start..end }
                .sortedBy { it.saleDateEpochDay },
            fieldNames = fieldNames
        )
    }

    private fun exportsDir(context: Context): File {
        val dir = File(context.cacheDir, "exports")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    data class SavedReport(
        val fileName: String,
        val locationLabel: String,
        val shareFile: File,
        val mimeType: String
    )

    fun shareSavedReport(context: Context, report: SavedReport) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            report.shareFile
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = report.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, report.fileName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Поделиться отчётом"))
    }

    private fun saveToDownloads(context: Context, cacheFile: File, mimeType: String): String {
        val fileName = cacheFile.name
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Не удалось создать файл в папке Загрузки.")
            resolver.openOutputStream(uri)?.use { out ->
                cacheFile.inputStream().use { inp -> inp.copyTo(out) }
            } ?: throw IllegalStateException("Не удалось записать файл в Загрузки.")
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            return "Загрузки"
        } else {
            val publicDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            val targetDir = if (publicDir.exists() || publicDir.mkdirs()) publicDir else context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            if (targetDir != null) {
                val dest = File(targetDir, fileName)
                cacheFile.copyTo(dest, overwrite = true)
                return if (targetDir == publicDir) "Загрузки" else "Память приложения (Downloads)"
            }
            return "Кэш приложения"
        }
    }

    private fun formatEpochDay(epochDay: Long): String =
        LocalDate.ofEpochDay(epochDay).format(dateFmt)

    private fun monthLabel(epochDay: Long): String {
        val m = LocalDate.ofEpochDay(epochDay).monthValue
        return monthNames.getOrElse(m - 1) { "" }
    }

    private fun formatDuration(totalMinutes: Int): String {
        val h = totalMinutes / 60
        val m = totalMinutes % 60
        return "%d:%02d".format(h, m)
    }

    private fun formatNum(value: Double): String {
        val bd = BigDecimal.valueOf(value).stripTrailingZeros()
        val s = bd.toPlainString()
        val parts = s.split(".")
        val intPart = parts[0].reversed().chunked(3).joinToString(" ").reversed()
        return if (parts.size > 1) "$intPart.${parts[1]}" else intPart
    }

    private fun xmlEscape(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    private fun colLetter(colIndexZeroBased: Int): String {
        var n = colIndexZeroBased
        val sb = StringBuilder()
        while (n >= 0) {
            sb.insert(0, ('A'.code + (n % 26)).toChar())
            n = (n / 26) - 1
        }
        return sb.toString()
    }

    // ==================== EXCEL (.xlsx) EXPORT ====================

    fun exportExcel(context: Context, uiState: GardenUiState, year: Int, fieldId: String?): Result<SavedReport> =
        runCatching {
            val mime = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            val data = prepareData(uiState, year, fieldId)
            val file = File(exportsDir(context), "${data.fileBaseName}.xlsx")
            val xlsxBytes = buildXlsxBytes(data)
            FileOutputStream(file).use { it.write(xlsxBytes) }
            val location = saveToDownloads(context, file, mime)
            SavedReport(fileName = file.name, locationLabel = location, shareFile = file, mimeType = mime)
        }

    private sealed class XCell {
        data class Str(val v: String, val style: Int = 0) : XCell()
        data class Num(val v: Double, val style: Int = 0) : XCell()
        data class Formula(val f: String, val style: Int = 0) : XCell()
    }

    private data class XSheet(
        val name: String,
        val colWidths: List<Double>,
        val rows: List<List<XCell>>
    )

    // Style indices (in xl/styles.xml):
    // 0 = normal text
    // 1 = title (14pt bold dark green)
    // 2 = table header (bold white on #174F2B)
    // 3 = normal alt row (#EAF4E5)
    // 4 = bold total row (#EAF4E5)
    // 5 = number normal (#,##0.##)
    // 6 = number alt row
    // 7 = number total bold (#,##0.## on #EAF4E5)
    // 8 = subtitle/muted

    private fun buildXlsxBytes(data: ExportData): ByteArray {
        val sheets = listOf(
            buildSummarySheet(data),
            buildIrrigationSheet(data),
            buildWorkSheet(data),
            buildTreatmentSheet(data),
            buildOtherExpensesSheet(data),
            buildHarvestSheet(data)
        )

        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            fun put(path: String, content: String) {
                zos.putNextEntry(ZipEntry(path))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }

            put("[Content_Types].xml", buildContentTypesXml(sheets.size))
            put("_rels/.rels", buildRootRelsXml())
            put("xl/workbook.xml", buildWorkbookXml(sheets))
            put("xl/_rels/workbook.xml.rels", buildWorkbookRelsXml(sheets.size))
            put("xl/styles.xml", buildStylesXml())

            sheets.forEachIndexed { idx, sheet ->
                put("xl/worksheets/sheet${idx + 1}.xml", buildSheetXml(sheet))
            }
        }
        return baos.toByteArray()
    }

    private fun buildSummarySheet(data: ExportData): XSheet {
        val rows = mutableListOf<List<XCell>>()
        rows.add(listOf(XCell.Str("ADIL FARM — Agro Manager", 1)))
        rows.add(listOf(XCell.Str("Годовой отчёт • ${data.year} • ${data.scopeLabel}", 8)))
        rows.add(emptyList())

        rows.add(
            listOf(
                XCell.Str("Месяц", 2),
                XCell.Str("Полив (ч:мин)", 2),
                XCell.Str("Полив (мин)", 2),
                XCell.Str("Работы", 2),
                XCell.Str("Защита и удобрения", 2),
                XCell.Str("Прочие расходы", 2),
                XCell.Str("Выручка (Урожай)", 2)
            )
        )

        val firstMonthRow = rows.size + 1 // 1-based Excel row (5)
        for (m in 1..12) {
            val irrMin = data.irrigation
                .filter { LocalDate.ofEpochDay(it.dateEpochDay).monthValue == m }
                .sumOf { it.durationHours * 60 + it.durationMinutes }
            val workSum = data.works
                .filter { LocalDate.ofEpochDay(it.dateEpochDay).monthValue == m }
                .fold(BigDecimal.ZERO) { a, r -> a.add(BigDecimal.valueOf(r.totalCost)) }
                .toDouble()
            val treatSum = data.treatments
                .filter { LocalDate.ofEpochDay(it.dateEpochDay).monthValue == m }
                .fold(BigDecimal.ZERO) { a, r -> a.add(BigDecimal.valueOf(r.cost)) }
                .toDouble()
            val otherSum = data.otherExpenses
                .filter { LocalDate.ofEpochDay(it.dateEpochDay).monthValue == m }
                .fold(BigDecimal.ZERO) { a, r -> a.add(BigDecimal.valueOf(r.cost)) }
                .toDouble()
            val harvSum = data.harvest
                .filter { LocalDate.ofEpochDay(it.saleDateEpochDay).monthValue == m }
                .fold(BigDecimal.ZERO) { a, r ->
                    a.add(BigDecimal.valueOf(r.quantityKg).multiply(BigDecimal.valueOf(r.pricePerKg)))
                }
                .toDouble()

            val alt = (m % 2 == 0)
            val txtS = if (alt) 3 else 0
            val numS = if (alt) 6 else 5
            rows.add(
                listOf(
                    XCell.Str(monthNames[m - 1], txtS),
                    XCell.Str(formatDuration(irrMin), txtS),
                    XCell.Num(irrMin.toDouble(), numS),
                    XCell.Num(workSum, numS),
                    XCell.Num(treatSum, numS),
                    XCell.Num(otherSum, numS),
                    XCell.Num(harvSum, numS)
                )
            )
        }
        val lastMonthRow = rows.size // 16
        val totalIrrMin = data.irrigation.sumOf { it.durationHours * 60 + it.durationMinutes }
        rows.add(
            listOf(
                XCell.Str("Итого за год", 4),
                XCell.Str(formatDuration(totalIrrMin), 4),
                XCell.Formula("SUM(C$firstMonthRow:C$lastMonthRow)", 7),
                XCell.Formula("SUM(D$firstMonthRow:D$lastMonthRow)", 7),
                XCell.Formula("SUM(E$firstMonthRow:E$lastMonthRow)", 7),
                XCell.Formula("SUM(F$firstMonthRow:F$lastMonthRow)", 7),
                XCell.Formula("SUM(G$firstMonthRow:G$lastMonthRow)", 7)
            )
        )
        val totalRow = rows.size // 17
        rows.add(emptyList())
        rows.add(listOf(XCell.Str("Итоговый результат", 2), XCell.Str("Значение", 2)))
        rows.add(listOf(XCell.Str("Всего расходов (Работы + Защита и удобр. + Прочие)", 0), XCell.Formula("D$totalRow+E$totalRow+F$totalRow", 5)))
        val expRow = rows.size // 20
        rows.add(listOf(XCell.Str("Выручка (Урожай)", 3), XCell.Formula("G$totalRow", 6)))
        val revRow = rows.size // 21
        rows.add(listOf(XCell.Str("Результат (Выручка − Расходы)", 4), XCell.Formula("B$revRow-B$expRow", 7)))

        return XSheet(
            name = "Сводка",
            colWidths = listOf(42.0, 15.0, 13.0, 15.0, 20.0, 16.0, 18.0),
            rows = rows
        )
    }

    private fun buildIrrigationSheet(data: ExportData): XSheet {
        val rows = mutableListOf<List<XCell>>()
        rows.add(listOf(XCell.Str("Полив • ${data.year} • ${data.scopeLabel}", 1)))
        rows.add(
            listOf(
                XCell.Str("Дата", 2),
                XCell.Str("Месяц", 2),
                XCell.Str("Участок", 2),
                XCell.Str("Длительность (ч:мин)", 2),
                XCell.Str("Минут всего", 2)
            )
        )
        val firstRow = rows.size + 1
        data.irrigation.forEachIndexed { i, r ->
            val alt = i % 2 == 1
            val txtS = if (alt) 3 else 0
            val numS = if (alt) 6 else 5
            val totalMin = r.durationHours * 60 + r.durationMinutes
            rows.add(
                listOf(
                    XCell.Str(formatEpochDay(r.dateEpochDay), txtS),
                    XCell.Str(monthLabel(r.dateEpochDay), txtS),
                    XCell.Str(data.fieldNames[r.fieldId] ?: "", txtS),
                    XCell.Str(formatDuration(totalMin), txtS),
                    XCell.Num(totalMin.toDouble(), numS)
                )
            )
        }
        val lastRow = rows.size
        val totalMin = data.irrigation.sumOf { it.durationHours * 60 + it.durationMinutes }
        rows.add(
            listOf(
                XCell.Str("Итого", 4),
                XCell.Str("", 4),
                XCell.Str("", 4),
                XCell.Str(formatDuration(totalMin), 4),
                if (data.irrigation.isEmpty()) XCell.Num(0.0, 7) else XCell.Formula("SUM(E$firstRow:E$lastRow)", 7)
            )
        )
        return XSheet("Полив", listOf(14.0, 14.0, 22.0, 20.0, 14.0), rows)
    }

    private fun buildWorkSheet(data: ExportData): XSheet {
        val rows = mutableListOf<List<XCell>>()
        rows.add(listOf(XCell.Str("Работы • ${data.year} • ${data.scopeLabel}", 1)))
        rows.add(
            listOf(
                XCell.Str("Дата", 2),
                XCell.Str("Месяц", 2),
                XCell.Str("Участок", 2),
                XCell.Str("Вид работы", 2),
                XCell.Str("Стоимость", 2),
                XCell.Str("Заметки", 2)
            )
        )
        val firstRow = rows.size + 1
        data.works.forEachIndexed { i, r ->
            val alt = i % 2 == 1
            val txtS = if (alt) 3 else 0
            val numS = if (alt) 6 else 5
            rows.add(
                listOf(
                    XCell.Str(formatEpochDay(r.dateEpochDay), txtS),
                    XCell.Str(monthLabel(r.dateEpochDay), txtS),
                    XCell.Str(data.fieldNames[r.fieldId] ?: "", txtS),
                    XCell.Str(r.workType, txtS),
                    XCell.Num(r.totalCost, numS),
                    XCell.Str(r.note, txtS)
                )
            )
        }
        val lastRow = rows.size
        rows.add(
            listOf(
                XCell.Str("Итого", 4),
                XCell.Str("", 4),
                XCell.Str("", 4),
                XCell.Str("", 4),
                if (data.works.isEmpty()) XCell.Num(0.0, 7) else XCell.Formula("SUM(E$firstRow:E$lastRow)", 7),
                XCell.Str("", 4)
            )
        )
        return XSheet("Работы", listOf(14.0, 14.0, 22.0, 26.0, 14.0, 28.0), rows)
    }

    private fun buildTreatmentSheet(data: ExportData): XSheet {
        val rows = mutableListOf<List<XCell>>()
        rows.add(listOf(XCell.Str("Защита и удобрения • ${data.year} • ${data.scopeLabel}", 1)))
        rows.add(
            listOf(
                XCell.Str("Дата", 2),
                XCell.Str("Месяц", 2),
                XCell.Str("Участок", 2),
                XCell.Str("Тип", 2),
                XCell.Str("Название", 2),
                XCell.Str("Кол-во", 2),
                XCell.Str("Ед.", 2),
                XCell.Str("Стоимость", 2),
                XCell.Str("Заметки", 2)
            )
        )
        val firstRow = rows.size + 1
        data.treatments.forEachIndexed { i, r ->
            val alt = i % 2 == 1
            val txtS = if (alt) 3 else 0
            val numS = if (alt) 6 else 5
            val typeLabel = if (r.type == TreatmentFertilizerType.FERTILIZER.name) "Удобрение" else "Защита"
            val unitLabel = if (r.unit == MeasurementUnit.KILOGRAMS.name) "кг" else "л"
            rows.add(
                listOf(
                    XCell.Str(formatEpochDay(r.dateEpochDay), txtS),
                    XCell.Str(monthLabel(r.dateEpochDay), txtS),
                    XCell.Str(data.fieldNames[r.fieldId] ?: "", txtS),
                    XCell.Str(typeLabel, txtS),
                    XCell.Str(r.productName, txtS),
                    XCell.Num(r.quantity, numS),
                    XCell.Str(unitLabel, txtS),
                    XCell.Num(r.cost, numS),
                    XCell.Str(r.note, txtS)
                )
            )
        }
        val lastRow = rows.size
        rows.add(
            listOf(
                XCell.Str("Итого: Защита", 3), XCell.Str("", 3), XCell.Str("", 3),
                XCell.Str("", 3), XCell.Str("", 3), XCell.Str("", 3), XCell.Str("", 3),
                if (data.treatments.isEmpty()) XCell.Num(0.0, 6)
                else XCell.Formula("SUMIF(D$firstRow:D$lastRow,\"Защита\",H$firstRow:H$lastRow)", 6),
                XCell.Str("", 3)
            )
        )
        rows.add(
            listOf(
                XCell.Str("Итого: Удобрение", 3), XCell.Str("", 3), XCell.Str("", 3),
                XCell.Str("", 3), XCell.Str("", 3), XCell.Str("", 3), XCell.Str("", 3),
                if (data.treatments.isEmpty()) XCell.Num(0.0, 6)
                else XCell.Formula("SUMIF(D$firstRow:D$lastRow,\"Удобрение\",H$firstRow:H$lastRow)", 6),
                XCell.Str("", 3)
            )
        )
        rows.add(
            listOf(
                XCell.Str("Итого всего", 4), XCell.Str("", 4), XCell.Str("", 4),
                XCell.Str("", 4), XCell.Str("", 4), XCell.Str("", 4), XCell.Str("", 4),
                if (data.treatments.isEmpty()) XCell.Num(0.0, 7)
                else XCell.Formula("SUM(H$firstRow:H$lastRow)", 7),
                XCell.Str("", 4)
            )
        )
        return XSheet("Защита и удобрения", listOf(14.0, 14.0, 20.0, 13.0, 24.0, 10.0, 7.0, 14.0, 26.0), rows)
    }

    private fun buildOtherExpensesSheet(data: ExportData): XSheet {
        val rows = mutableListOf<List<XCell>>()
        rows.add(listOf(XCell.Str("Прочие расходы • ${data.year} • ${data.scopeLabel}", 1)))
        rows.add(
            listOf(
                XCell.Str("Дата", 2),
                XCell.Str("Месяц", 2),
                XCell.Str("Участок", 2),
                XCell.Str("Название", 2),
                XCell.Str("Стоимость", 2),
                XCell.Str("Заметки", 2)
            )
        )
        val firstRow = rows.size + 1
        data.otherExpenses.forEachIndexed { i, r ->
            val alt = i % 2 == 1
            val txtS = if (alt) 3 else 0
            val numS = if (alt) 6 else 5
            rows.add(
                listOf(
                    XCell.Str(formatEpochDay(r.dateEpochDay), txtS),
                    XCell.Str(monthLabel(r.dateEpochDay), txtS),
                    XCell.Str(data.fieldNames[r.fieldId] ?: "", txtS),
                    XCell.Str(r.title, txtS),
                    XCell.Num(r.cost, numS),
                    XCell.Str(r.note, txtS)
                )
            )
        }
        val lastRow = rows.size
        rows.add(
            listOf(
                XCell.Str("Итого", 4),
                XCell.Str("", 4),
                XCell.Str("", 4),
                XCell.Str("", 4),
                if (data.otherExpenses.isEmpty()) XCell.Num(0.0, 7) else XCell.Formula("SUM(E$firstRow:E$lastRow)", 7),
                XCell.Str("", 4)
            )
        )
        return XSheet("Прочие расходы", listOf(14.0, 14.0, 22.0, 26.0, 14.0, 28.0), rows)
    }

    private fun buildHarvestSheet(data: ExportData): XSheet {
        val rows = mutableListOf<List<XCell>>()
        rows.add(listOf(XCell.Str("Урожай (продажи) • ${data.year} • ${data.scopeLabel}", 1)))
        rows.add(
            listOf(
                XCell.Str("Дата", 2),
                XCell.Str("Месяц", 2),
                XCell.Str("Участок", 2),
                XCell.Str("Продукт", 2),
                XCell.Str("Кол-во (кг)", 2),
                XCell.Str("Цена за 1 кг", 2),
                XCell.Str("Сумма", 2),
                XCell.Str("Заметки", 2)
            )
        )
        val firstRow = rows.size + 1
        data.harvest.forEachIndexed { i, r ->
            val alt = i % 2 == 1
            val txtS = if (alt) 3 else 0
            val numS = if (alt) 6 else 5
            val rowNum = firstRow + i
            rows.add(
                listOf(
                    XCell.Str(formatEpochDay(r.saleDateEpochDay), txtS),
                    XCell.Str(monthLabel(r.saleDateEpochDay), txtS),
                    XCell.Str(data.fieldNames[r.fieldId] ?: "", txtS),
                    XCell.Str(r.productName, txtS),
                    XCell.Num(r.quantityKg, numS),
                    XCell.Num(r.pricePerKg, numS),
                    XCell.Formula("E$rowNum*F$rowNum", numS),
                    XCell.Str(r.note, txtS)
                )
            )
        }
        val lastRow = rows.size
        // Намеренно не суммируем килограммы разных культур — только общую выручку!
        rows.add(
            listOf(
                XCell.Str("Итого выручка", 4),
                XCell.Str("", 4),
                XCell.Str("", 4),
                XCell.Str("", 4),
                XCell.Str("—", 4),
                XCell.Str("", 4),
                if (data.harvest.isEmpty()) XCell.Num(0.0, 7) else XCell.Formula("SUM(G$firstRow:G$lastRow)", 7),
                XCell.Str("", 4)
            )
        )
        return XSheet("Урожай", listOf(14.0, 14.0, 20.0, 22.0, 13.0, 14.0, 15.0, 26.0), rows)
    }

    private fun buildContentTypesXml(sheetCount: Int): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
        sb.append("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
        sb.append("""<Default Extension="xml" ContentType="application/xml"/>""")
        sb.append("""<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""")
        sb.append("""<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""")
        for (i in 1..sheetCount) {
            sb.append("""<Override PartName="/xl/worksheets/sheet$i.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""")
        }
        sb.append("</Types>")
        return sb.toString()
    }

    private fun buildRootRelsXml(): String =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
            """<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>""" +
            """</Relationships>"""

    private fun buildWorkbookXml(sheets: List<XSheet>): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">""")
        sb.append("<sheets>")
        sheets.forEachIndexed { idx, s ->
            sb.append("""<sheet name="${xmlEscape(s.name)}" sheetId="${idx + 1}" r:id="rId${idx + 1}"/>""")
        }
        sb.append("</sheets></workbook>")
        return sb.toString()
    }

    private fun buildWorkbookRelsXml(sheetCount: Int): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
        for (i in 1..sheetCount) {
            sb.append("""<Relationship Id="rId$i" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet$i.xml"/>""")
        }
        sb.append("""<Relationship Id="rId${sheetCount + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""")
        sb.append("</Relationships>")
        return sb.toString()
    }

    private fun buildStylesXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <numFmts count="1">
    <numFmt numFmtId="164" formatCode="#,##0.##"/>
  </numFmts>
  <fonts count="5">
    <font><sz val="11"/><color rgb="FF233026"/><name val="Calibri"/></font>
    <font><b/><sz val="14"/><color rgb="FF174F2B"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><color rgb="FF174F2B"/><name val="Calibri"/></font>
    <font><sz val="10"/><color rgb="FF647066"/><name val="Calibri"/></font>
  </fonts>
  <fills count="4">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FF174F2B"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFEAF4E5"/></patternFill></fill>
  </fills>
  <borders count="2">
    <border><left/><right/><top/><bottom/><diagonal/></border>
    <border>
      <left style="thin"><color rgb="FFDDE8D8"/></left>
      <right style="thin"><color rgb="FFDDE8D8"/></right>
      <top style="thin"><color rgb="FFDDE8D8"/></top>
      <bottom style="thin"><color rgb="FFDDE8D8"/></bottom>
      <diagonal/>
    </border>
  </borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="9">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="1" applyBorder="1" applyAlignment="1"><alignment vertical="center" wrapText="1"/></xf>
    <xf numFmtId="0" fontId="1" fillId="0" borderId="0" applyFont="1"/>
    <xf numFmtId="0" fontId="2" fillId="2" borderId="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center" wrapText="1"/></xf>
    <xf numFmtId="0" fontId="0" fillId="3" borderId="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment vertical="center" wrapText="1"/></xf>
    <xf numFmtId="0" fontId="3" fillId="3" borderId="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment vertical="center"/></xf>
    <xf numFmtId="164" fontId="0" fillId="0" borderId="1" applyNumberFormat="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="164" fontId="0" fillId="3" borderId="1" applyNumberFormat="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="164" fontId="3" fillId="3" borderId="1" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="0" fontId="4" fillId="0" borderId="0" applyFont="1"/>
  </cellXfs>
</styleSheet>"""

    private fun buildSheetXml(sheet: XSheet): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        sb.append("<cols>")
        sheet.colWidths.forEachIndexed { idx, w ->
            sb.append("""<col min="${idx + 1}" max="${idx + 1}" width="$w" customWidth="1"/>""")
        }
        sb.append("</cols><sheetData>")
        sheet.rows.forEachIndexed { rIdx, row ->
            val rNum = rIdx + 1
            sb.append("""<row r="$rNum">""")
            row.forEachIndexed { cIdx, cell ->
                val ref = "${colLetter(cIdx)}$rNum"
                when (cell) {
                    is XCell.Str -> sb.append("""<c r="$ref" s="${cell.style}" t="inlineStr"><is><t xml:space="preserve">${xmlEscape(cell.v)}</t></is></c>""")
                    is XCell.Num -> sb.append("""<c r="$ref" s="${cell.style}"><v>${BigDecimal.valueOf(cell.v).stripTrailingZeros().toPlainString()}</v></c>""")
                    is XCell.Formula -> sb.append("""<c r="$ref" s="${cell.style}"><f>${xmlEscape(cell.f)}</f></c>""")
                }
            }
            sb.append("</row>")
        }
        sb.append("</sheetData></worksheet>")
        return sb.toString()
    }

    // ==================== PDF (.pdf) EXPORT ====================

    fun exportPdf(context: Context, uiState: GardenUiState, year: Int, fieldId: String?): Result<SavedReport> =
        runCatching {
            val data = prepareData(uiState, year, fieldId)
            val file = File(exportsDir(context), "${data.fileBaseName}.pdf")

            val pageWidth = 595 // A4 points
            val pageHeight = 842
            val margin = 36f
            val contentWidth = pageWidth - margin * 2

            val pdf = PdfDocument()
            var pageNum = 1
            var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
            var canvas: Canvas = page.canvas
            var y = margin + 10f

            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#174F2B")
                textSize = 18f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#647066")
                textSize = 10f
            }
            val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#174F2B")
                textSize = 12.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#233026")
                textSize = 9.5f
            }
            val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#233026")
                textSize = 9.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val headerTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 9f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val fillHeader = Paint().apply { color = Color.parseColor("#174F2B") }
            val fillAlt = Paint().apply { color = Color.parseColor("#EAF4E5") }
            val fillBlue = Paint().apply { color = Color.parseColor("#E8F4FB") }
            val linePaint = Paint().apply {
                color = Color.parseColor("#174F2B")
                strokeWidth = 1.5f
            }

            fun newPageIfNeeded(neededHeight: Float) {
                if (y + neededHeight > pageHeight - margin - 20f) {
                    subPaint.textAlign = Paint.Align.CENTER
                    canvas.drawText("ADIL FARM • ${data.year} • Стр. $pageNum", pageWidth / 2f, pageHeight - 16f, subPaint)
                    subPaint.textAlign = Paint.Align.LEFT
                    pdf.finishPage(page)
                    pageNum++
                    page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                    canvas = page.canvas
                    y = margin + 10f
                }
            }

            fun drawRow(cols: List<Pair<String, Float>>, bg: Paint?, paint: Paint, rowH: Float = 18f) {
                newPageIfNeeded(rowH + 4f)
                bg?.let { canvas.drawRect(margin, y, margin + contentWidth, y + rowH, it) }
                var x = margin + 6f
                cols.forEach { (txt, w) ->
                    val maxChars = (w / 5.1f).toInt().coerceAtLeast(4)
                    val shown = if (txt.length > maxChars) txt.take(maxChars - 1) + "…" else txt
                    canvas.drawText(shown, x, y + rowH - 5.5f, paint)
                    x += w
                }
                y += rowH
            }

            // Header
            canvas.drawText("ADIL FARM — Agro Manager", margin, y + 12f, titlePaint)
            y += 22f
            canvas.drawText("Годовой отчёт • ${data.year} • ${data.scopeLabel}", margin, y + 6f, subPaint)
            y += 14f
            canvas.drawLine(margin, y, margin + contentWidth, y, linePaint)
            y += 16f

            // Finance summary
            val workTotal = data.works.fold(BigDecimal.ZERO) { a, r -> a.add(BigDecimal.valueOf(r.totalCost)) }.toDouble()
            val treatTotal = data.treatments.fold(BigDecimal.ZERO) { a, r -> a.add(BigDecimal.valueOf(r.cost)) }.toDouble()
            val otherTotal = data.otherExpenses.fold(BigDecimal.ZERO) { a, r -> a.add(BigDecimal.valueOf(r.cost)) }.toDouble()
            val totalExp = workTotal + treatTotal + otherTotal
            val harvestTotal = data.harvest.fold(BigDecimal.ZERO) { a, r ->
                a.add(BigDecimal.valueOf(r.quantityKg).multiply(BigDecimal.valueOf(r.pricePerKg)))
            }.toDouble()
            val net = harvestTotal - totalExp

            canvas.drawText("1. Финансы", margin, y + 8f, sectionPaint)
            y += 14f
            drawRow(listOf("Показатель" to contentWidth * 0.65f, "Сумма" to contentWidth * 0.35f), fillHeader, headerTextPaint)
            drawRow(listOf("Выручка (Урожай)" to contentWidth * 0.65f, formatNum(harvestTotal) to contentWidth * 0.35f), null, textPaint)
            drawRow(listOf("Работы" to contentWidth * 0.65f, formatNum(workTotal) to contentWidth * 0.35f), fillAlt, textPaint)
            drawRow(listOf("Защита и удобрения" to contentWidth * 0.65f, formatNum(treatTotal) to contentWidth * 0.35f), null, textPaint)
            drawRow(listOf("Прочие расходы" to contentWidth * 0.65f, formatNum(otherTotal) to contentWidth * 0.35f), fillAlt, textPaint)
            drawRow(listOf("Всего расходов" to contentWidth * 0.65f, formatNum(totalExp) to contentWidth * 0.35f), null, boldPaint)
            drawRow(listOf("Результат (Выручка − Расходы)" to contentWidth * 0.65f, formatNum(net) to contentWidth * 0.35f), fillAlt, boldPaint)
            y += 14f

            // Irrigation summary & dates
            newPageIfNeeded(60f)
            val totalIrrMin = data.irrigation.sumOf { it.durationHours * 60 + it.durationMinutes }
            canvas.drawText("2. Полив", margin, y + 8f, sectionPaint)
            y += 14f
            drawRow(listOf("Всего времени полива за год" to contentWidth * 0.65f, formatDuration(totalIrrMin) to contentWidth * 0.35f), fillBlue, boldPaint)
            if (data.irrigation.isNotEmpty()) {
                drawRow(
                    listOf("Дата" to contentWidth * 0.22f, "Участок" to contentWidth * 0.50f, "Длительность" to contentWidth * 0.28f),
                    fillHeader,
                    headerTextPaint
                )
                data.irrigation.forEachIndexed { i, r ->
                    drawRow(
                        listOf(
                            formatEpochDay(r.dateEpochDay) to contentWidth * 0.22f,
                            (data.fieldNames[r.fieldId] ?: "") to contentWidth * 0.50f,
                            formatDuration(r.durationHours * 60 + r.durationMinutes) to contentWidth * 0.28f
                        ),
                        if (i % 2 == 1) fillAlt else null,
                        textPaint
                    )
                }
            }
            y += 14f

            // Work details
            if (data.works.isNotEmpty()) {
                newPageIfNeeded(48f)
                canvas.drawText("3. Работы", margin, y + 8f, sectionPaint)
                y += 14f
                drawRow(
                    listOf("Дата" to contentWidth * 0.17f, "Участок" to contentWidth * 0.25f, "Работа" to contentWidth * 0.38f, "Стоимость" to contentWidth * 0.20f),
                    fillHeader, headerTextPaint
                )
                data.works.forEachIndexed { i, r ->
                    drawRow(
                        listOf(
                            formatEpochDay(r.dateEpochDay) to contentWidth * 0.17f,
                            (data.fieldNames[r.fieldId] ?: "") to contentWidth * 0.25f,
                            r.workType to contentWidth * 0.38f,
                            formatNum(r.totalCost) to contentWidth * 0.20f
                        ),
                        if (i % 2 == 1) fillAlt else null, textPaint
                    )
                }
                y += 14f
            }

            // Treatment & Fertilizer details
            if (data.treatments.isNotEmpty()) {
                newPageIfNeeded(48f)
                canvas.drawText("4. Защита и удобрения", margin, y + 8f, sectionPaint)
                y += 14f
                drawRow(
                    listOf("Дата" to contentWidth * 0.16f, "Тип" to contentWidth * 0.16f, "Название" to contentWidth * 0.34f, "Кол-во" to contentWidth * 0.15f, "Сумма" to contentWidth * 0.19f),
                    fillHeader, headerTextPaint
                )
                data.treatments.forEachIndexed { i, r ->
                    val tLabel = if (r.type == TreatmentFertilizerType.FERTILIZER.name) "Удобрение" else "Защита"
                    val uLabel = if (r.unit == MeasurementUnit.KILOGRAMS.name) "кг" else "л"
                    drawRow(
                        listOf(
                            formatEpochDay(r.dateEpochDay) to contentWidth * 0.16f,
                            tLabel to contentWidth * 0.16f,
                            r.productName to contentWidth * 0.34f,
                            "${formatNum(r.quantity)} $uLabel" to contentWidth * 0.15f,
                            formatNum(r.cost) to contentWidth * 0.19f
                        ),
                        if (i % 2 == 1) fillAlt else null, textPaint
                    )
                }
                y += 14f
            }

            // Other expenses details
            if (data.otherExpenses.isNotEmpty()) {
                newPageIfNeeded(48f)
                canvas.drawText("5. Прочие расходы", margin, y + 8f, sectionPaint)
                y += 14f
                drawRow(
                    listOf("Дата" to contentWidth * 0.17f, "Участок" to contentWidth * 0.25f, "Название" to contentWidth * 0.38f, "Стоимость" to contentWidth * 0.20f),
                    fillHeader, headerTextPaint
                )
                data.otherExpenses.forEachIndexed { i, r ->
                    drawRow(
                        listOf(
                            formatEpochDay(r.dateEpochDay) to contentWidth * 0.17f,
                            (data.fieldNames[r.fieldId] ?: "") to contentWidth * 0.25f,
                            r.title to contentWidth * 0.38f,
                            formatNum(r.cost) to contentWidth * 0.20f
                        ),
                        if (i % 2 == 1) fillAlt else null, textPaint
                    )
                }
                y += 14f
            }

            // Harvest sales details
            if (data.harvest.isNotEmpty()) {
                newPageIfNeeded(48f)
                canvas.drawText("6. Урожай (продажи)", margin, y + 8f, sectionPaint)
                y += 14f
                drawRow(
                    listOf("Дата" to contentWidth * 0.16f, "Продукт" to contentWidth * 0.30f, "Кг" to contentWidth * 0.15f, "Цена/кг" to contentWidth * 0.17f, "Сумма" to contentWidth * 0.22f),
                    fillHeader, headerTextPaint
                )
                data.harvest.forEachIndexed { i, r ->
                    drawRow(
                        listOf(
                            formatEpochDay(r.saleDateEpochDay) to contentWidth * 0.16f,
                            r.productName to contentWidth * 0.30f,
                            formatNum(r.quantityKg) to contentWidth * 0.15f,
                            formatNum(r.pricePerKg) to contentWidth * 0.17f,
                            formatNum(r.totalAmount) to contentWidth * 0.22f
                        ),
                        if (i % 2 == 1) fillAlt else null, textPaint
                    )
                }
            }

            subPaint.textAlign = Paint.Align.CENTER
            canvas.drawText("ADIL FARM • ${data.year} • Стр. $pageNum", pageWidth / 2f, pageHeight - 16f, subPaint)
            pdf.finishPage(page)

            FileOutputStream(file).use { pdf.writeTo(it) }
            pdf.close()

            val mime = "application/pdf"
            val location = saveToDownloads(context, file, mime)
            SavedReport(fileName = file.name, locationLabel = location, shareFile = file, mimeType = mime)
        }
}
