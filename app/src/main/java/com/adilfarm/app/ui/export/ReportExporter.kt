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
import com.adilfarm.app.domain.model.DiaryNote
import com.adilfarm.app.domain.model.FeedRecord
import com.adilfarm.app.domain.model.FeedUnit
import com.adilfarm.app.domain.model.MeasurementUnit
import com.adilfarm.app.domain.model.ProductRecord
import com.adilfarm.app.domain.model.ProductUnit
import com.adilfarm.app.domain.model.VetRecord
import com.adilfarm.app.domain.model.TreatmentFertilizerType
import com.adilfarm.app.domain.model.effectiveItems
import com.adilfarm.app.ui.i18n.AppLanguage
import com.adilfarm.app.ui.i18n.LanguageManager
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

    private data class ReportTexts(
        val months: List<String>,
        val allPlots: String,
        val plotFallback: String,
        val shareChooser: String,
        val downloadsLabel: String,
        val appDownloadsLabel: String,
        val appCacheLabel: String,
        val errCreateDownload: String,
        val errWriteDownload: String,
        val annualReport: String,
        val month: String,
        val irrHourMin: String,
        val irrMin: String,
        val works: String,
        val treatment: String,
        val otherExpenses: String,
        val revenueHarvest: String,
        val totalForYear: String,
        val finalResult: String,
        val valueCol: String,
        val totalExpensesFormulaLabel: String,
        val netResultLabel: String,
        val sheetSummary: String,
        val sheetIrrigation: String,
        val sheetWorks: String,
        val sheetTreatment: String,
        val sheetOther: String,
        val sheetHarvest: String,
        val date: String,
        val plot: String,
        val durationHourMin: String,
        val totalMinutes: String,
        val total: String,
        val workType: String,
        val cost: String,
        val notes: String,
        val type: String,
        val name: String,
        val qty: String,
        val unit: String,
        val typeFertilizer: String,
        val typeProtection: String,
        val unitKg: String,
        val unitL: String,
        val totalProtection: String,
        val totalFertilizer: String,
        val totalAll: String,
        val harvestSalesTitle: String,
        val product: String,
        val qtyKg: String,
        val pricePerKg: String,
        val amount: String,
        val totalRevenue: String,
        val pageLabel: String,
        val pdfSec1Finance: String,
        val indicatorCol: String,
        val totalExpensesLabel: String,
        val pdfSec2Irr: String,
        val totalIrrYear: String,
        val durationShort: String,
        val pdfSec3Works: String,
        val workShort: String,
        val pdfSec4Treat: String,
        val pdfSec5Other: String,
        val pdfSec6Harvest: String,
        val kgShort: String,
        val priceKgShort: String,
        val safeAllPlots: String,
        val safePlotFallback: String,
        val allLabel: String,
        val farmLabel: String,
        val farmOrPlotLabel: String,
        val feedLabel: String,
        val vetLabel: String,
        val productsLabel: String,
        val revenueProducts: String,
        val revenueTotal: String,
        val unitBale: String,
        val unitBag: String,
        val unitPcs: String,
        val unitFrame: String,
        val pricePerUnit: String,
        val feedNameCol: String,
        val vetServiceCol: String,
        val productNameCol: String,
        val totalExpensesAllLabel: String,
        val safeAll: String,
        val diarySheetName: String,
        val diarySectionTitle: String,
        val diaryColTitle: String,
        val diaryColNote: String,
        val diaryNoteFallback: String
    )

    private val ruTexts = ReportTexts(
        months = listOf(
            "Январь", "Февраль", "Март", "Апрель", "Май", "Июнь",
            "Июль", "Август", "Сентябрь", "Октябрь", "Ноябрь", "Декабрь"
        ),
        allPlots = "Все участки",
        plotFallback = "Участок",
        shareChooser = "Поделиться отчётом",
        downloadsLabel = "Загрузки",
        appDownloadsLabel = "Память приложения (Downloads)",
        appCacheLabel = "Кэш приложения",
        errCreateDownload = "Не удалось создать файл в папке Загрузки.",
        errWriteDownload = "Не удалось записать файл в Загрузки.",
        annualReport = "Годовой отчёт",
        month = "Месяц",
        irrHourMin = "Полив (ч:мин)",
        irrMin = "Полив (мин)",
        works = "Работы",
        treatment = "Защита и удобрения",
        otherExpenses = "Прочие расходы",
        revenueHarvest = "Выручка (Урожай)",
        totalForYear = "Итого за год",
        finalResult = "Итоговый результат",
        valueCol = "Значение",
        totalExpensesFormulaLabel = "Всего расходов (Работы + Защита и удобр. + Прочие)",
        netResultLabel = "Результат (Выручка − Расходы)",
        sheetSummary = "Сводка",
        sheetIrrigation = "Полив",
        sheetWorks = "Работы",
        sheetTreatment = "Защита и удобрения",
        sheetOther = "Прочие расходы",
        sheetHarvest = "Урожай",
        date = "Дата",
        plot = "Участок",
        durationHourMin = "Длительность (ч:мин)",
        totalMinutes = "Минут всего",
        total = "Итого",
        workType = "Вид работы",
        cost = "Стоимость",
        notes = "Заметки",
        type = "Тип",
        name = "Название",
        qty = "Кол-во",
        unit = "Ед.",
        typeFertilizer = "Удобрение",
        typeProtection = "Защита",
        unitKg = "кг",
        unitL = "л",
        totalProtection = "Итого: Защита",
        totalFertilizer = "Итого: Удобрение",
        totalAll = "Итого всего",
        harvestSalesTitle = "Урожай (продажи)",
        product = "Продукт",
        qtyKg = "Кол-во (кг)",
        pricePerKg = "Цена за 1 кг",
        amount = "Сумма",
        totalRevenue = "Итого выручка",
        pageLabel = "Стр.",
        pdfSec1Finance = "1. Финансы",
        indicatorCol = "Показатель",
        totalExpensesLabel = "Всего расходов",
        pdfSec2Irr = "2. Полив",
        totalIrrYear = "Всего времени полива за год",
        durationShort = "Длительность",
        pdfSec3Works = "3. Работы",
        workShort = "Работа",
        pdfSec4Treat = "4. Защита и удобрения",
        pdfSec5Other = "5. Прочие расходы",
        pdfSec6Harvest = "6. Урожай (продажи)",
        kgShort = "Кг",
        priceKgShort = "Цена/кг",
        safeAllPlots = "Vse_uchastki",
        safePlotFallback = "Uchastok",
        allLabel = "Все",
        farmLabel = "Ферма",
        farmOrPlotLabel = "Участок / Ферма",
        feedLabel = "Корма",
        vetLabel = "Ветеринария",
        productsLabel = "Продукция",
        revenueProducts = "Выручка (Продукция)",
        revenueTotal = "Выручка (всего)",
        unitBale = "тюк",
        unitBag = "мешок",
        unitPcs = "шт",
        unitFrame = "рамка",
        pricePerUnit = "Цена за ед.",
        feedNameCol = "Название корма",
        vetServiceCol = "Препарат / услуга",
        productNameCol = "Название продукции",
        totalExpensesAllLabel = "Всего расходов",
        safeAll = "Vse",
        diarySheetName = "Дневник",
        diarySectionTitle = "Дневник наблюдений",
        diaryColTitle = "Заголовок",
        diaryColNote = "Заметка",
        diaryNoteFallback = "Запись"
    )

    private val hyTexts = ReportTexts(
        months = listOf(
            "Հունվար", "Փետրվար", "Մարտ", "Ապրիլ", "Մայիս", "Հունիս",
            "Հուլիս", "Օգոստոս", "Սեպտեմբեր", "Հոկտեմբեր", "Նոյեմբեր", "Դեկտեմբեր"
        ),
        allPlots = "Բոլոր հողամասերը",
        plotFallback = "Հողամաս",
        shareChooser = "Կիսվել հաշվետվությամբ",
        downloadsLabel = "Ներբեռնումներ (Downloads)",
        appDownloadsLabel = "Հավելվածի հիշողություն (Downloads)",
        appCacheLabel = "Հավելվածի քեշ",
        errCreateDownload = "Չստացվեց ստեղծել ֆայլը Downloads պանակում։",
        errWriteDownload = "Չստացվեց գրել ֆայլը Downloads պանակում։",
        annualReport = "Տարեկան հաշվետվություն",
        month = "Ամիս",
        irrHourMin = "Ոռոգում (ժ:ր)",
        irrMin = "Ոռոգում (ր)",
        works = "Աշխատանքներ",
        treatment = "Բուժում և պարարտացում",
        otherExpenses = "Այլ ծախսեր",
        revenueHarvest = "Եկամուտ (Արտադրանք)",
        totalForYear = "Ամբողջ տարվա ընդհանուր",
        finalResult = "Վերջնական արդյունք",
        valueCol = "Գումար / Քանակ",
        totalExpensesFormulaLabel = "Ընդհանուր ծախս (Աշխատանքներ + Բուժում և պար. + Այլ)",
        netResultLabel = "Զուտ եկամուտ (Եկամուտ − Ծախս)",
        sheetSummary = "Ամփոփում",
        sheetIrrigation = "Ոռոգում",
        sheetWorks = "Աշխատանքներ",
        sheetTreatment = "Բուժում և պարարտացում",
        sheetOther = "Այլ ծախսեր",
        sheetHarvest = "Արտադրանք",
        date = "Ամսաթիվ",
        plot = "Հողամաս",
        durationHourMin = "Տևողություն (ժ:ր)",
        totalMinutes = "Ընդհանուր րոպե",
        total = "Ընդհանուր",
        workType = "Աշխատանքի տեսակ",
        cost = "Գին / Ծախս",
        notes = "Նշումներ",
        type = "Տեսակ",
        name = "Անվանում",
        qty = "Քանակ",
        unit = "Միավոր",
        typeFertilizer = "Պարարտացում",
        typeProtection = "Բուժում",
        unitKg = "կգ",
        unitL = "լ",
        totalProtection = "Ընդհանուր՝ Բուժում",
        totalFertilizer = "Ընդհանուր՝ Պարարտացում",
        totalAll = "Ընդհանուր",
        harvestSalesTitle = "Արտադրանքի վաճառք",
        product = "Արտադրանք",
        qtyKg = "Քանակ (կգ)",
        pricePerKg = "1 կգ գինը",
        amount = "Գումար",
        totalRevenue = "Ընդհանուր եկամուտ",
        pageLabel = "Էջ",
        pdfSec1Finance = "1. Ֆինանսներ",
        indicatorCol = "Ցուցանիշ",
        totalExpensesLabel = "Ընդհանուր ծախս",
        pdfSec2Irr = "2. Ոռոգում",
        totalIrrYear = "Տարվա ընդհանուր ոռոգման ժամանակը",
        durationShort = "Տևողություն",
        pdfSec3Works = "3. Աշխատանքներ",
        workShort = "Աշխատանք",
        pdfSec4Treat = "4. Բուժում և պարարտացում",
        pdfSec5Other = "5. Այլ ծախսեր",
        pdfSec6Harvest = "6. Արտադրանքի վաճառք",
        kgShort = "Կգ",
        priceKgShort = "Գին/կգ",
        safeAllPlots = "Bolor_hoghamasery",
        safePlotFallback = "Hoghamas",
        allLabel = "Բոլորը",
        farmLabel = "Ֆերմա",
        farmOrPlotLabel = "Հողամաս / Ֆերմա",
        feedLabel = "Կերեր",
        vetLabel = "Բուժում և կանխարգելում",
        productsLabel = "Արտադրանք",
        revenueProducts = "Եկամուտ (Արտադրանք)",
        revenueTotal = "Ընդհանուր եկամուտ",
        unitBale = "հակ",
        unitBag = "պարկ",
        unitPcs = "հատ",
        unitFrame = "շրջանակ",
        pricePerUnit = "Միավորի գինը",
        feedNameCol = "Կերի անվանումը",
        vetServiceCol = "Դեղեր և ծառայություն",
        productNameCol = "Արտադրանքի անվանումը",
        totalExpensesAllLabel = "Ընդհանուր ծախս",
        safeAll = "Bolory",
        diarySheetName = "Օրագիր",
        diarySectionTitle = "Դիտարկումների օրագիր",
        diaryColTitle = "Վերնագիր",
        diaryColNote = "Գրառում",
        diaryNoteFallback = "Գրառում"
    )

    private fun textsFor(context: Context): ReportTexts =
        if (LanguageManager.getSavedLanguage(context) == AppLanguage.HY) hyTexts else ruTexts

    private val ruLocale = Locale("ru", "RU")
    private val dateFmt = DateTimeFormatter.ofPattern("dd.MM.yyyy", ruLocale)

    private data class ExportData(
        val year: Int,
        val scopeLabel: String,
        val fileBaseName: String,
        val isSingleFarm: Boolean,
        val isSinglePlot: Boolean,
        val hasFarmsInScope: Boolean,
        val irrigation: List<com.adilfarm.app.domain.model.IrrigationRecord>,
        val works: List<com.adilfarm.app.domain.model.WorkRecord>,
        val treatments: List<com.adilfarm.app.domain.model.TreatmentFertilizerRecord>,
        val otherExpenses: List<com.adilfarm.app.domain.model.OtherExpenseRecord>,
        val harvest: List<com.adilfarm.app.domain.model.HarvestSaleRecord>,
        val feed: List<FeedRecord>,
        val vet: List<VetRecord>,
        val products: List<ProductRecord>,
        val diaryNotes: List<DiaryNote>,
        val fieldNames: Map<String, String>,
        val t: ReportTexts
    )

    private fun feedUnitText(raw: String, t: ReportTexts): String =
        when (FeedUnit.fromNameOrDefault(raw)) {
            FeedUnit.KG -> t.unitKg
            FeedUnit.BALE -> t.unitBale
            FeedUnit.BAG -> t.unitBag
        }

    private fun productUnitText(raw: String, t: ReportTexts): String =
        when (ProductUnit.fromNameOrDefault(raw)) {
            ProductUnit.KG -> t.unitKg
            ProductUnit.L -> t.unitL
            ProductUnit.PCS -> t.unitPcs
            ProductUnit.FRAME -> t.unitFrame
        }

    private fun prepareData(context: Context, uiState: GardenUiState, year: Int, fieldId: String?): ExportData {
        val t = textsFor(context)
        val today = LocalDate.now()
        val start = LocalDate.of(year, 1, 1).toEpochDay()
        val end = if (year == today.year) today.toEpochDay() else LocalDate.of(year, 12, 31).toEpochDay()
        val fieldNames = uiState.fields.associate { it.id to it.name }
        val selectedField = fieldId?.let { id -> uiState.fields.firstOrNull { it.id == id } }
        val isSingleFarm = selectedField?.isCattle == true
        val isSinglePlot = selectedField != null && !selectedField.isCattle
        val hasAnyFarm = uiState.fields.any { it.isCattle }
        val hasFarmsInScope = isSingleFarm || (fieldId == null && hasAnyFarm)
        val scopeLabel = when {
            fieldId == null -> if (hasAnyFarm) t.allLabel else t.allPlots
            else -> fieldNames[fieldId] ?: if (isSingleFarm) t.farmLabel else t.plotFallback
        }
        val safeScope = when {
            fieldId == null -> if (hasAnyFarm) t.safeAll else t.safeAllPlots
            else -> scopeLabel
                .replace(Regex("[^A-Za-zА-Яа-я\u0530-\u058F0-9]+"), "_")
                .trim('_')
                .ifBlank { t.safePlotFallback }
        }

        return ExportData(
            year = year,
            scopeLabel = scopeLabel,
            fileBaseName = "ADIL_FARM_${year}_${safeScope}",
            isSingleFarm = isSingleFarm,
            isSinglePlot = isSinglePlot,
            hasFarmsInScope = hasFarmsInScope,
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
            feed = uiState.feedRecords
                .filter { (fieldId == null || it.fieldId == fieldId) && it.dateEpochDay in start..end }
                .sortedBy { it.dateEpochDay },
            vet = uiState.vetRecords
                .filter { (fieldId == null || it.fieldId == fieldId) && it.dateEpochDay in start..end }
                .sortedBy { it.dateEpochDay },
            products = uiState.productRecords
                .filter { (fieldId == null || it.fieldId == fieldId) && it.dateEpochDay in start..end }
                .sortedBy { it.dateEpochDay },
            diaryNotes = uiState.diaryNotes
                .filter { fieldId == null && it.dateEpochDay in start..end }
                .sortedBy { it.dateEpochDay },
            fieldNames = fieldNames,
            t = t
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
        context.startActivity(Intent.createChooser(intent, textsFor(context).shareChooser))
    }

    private fun saveToDownloads(context: Context, cacheFile: File, mimeType: String, t: ReportTexts): String {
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
                ?: throw IllegalStateException(t.errCreateDownload)
            resolver.openOutputStream(uri)?.use { out ->
                cacheFile.inputStream().use { inp -> inp.copyTo(out) }
            } ?: throw IllegalStateException(t.errWriteDownload)
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            return t.downloadsLabel
        } else {
            val publicDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            val savedPublic = runCatching {
                if (publicDir.exists() || publicDir.mkdirs()) {
                    val dest = File(publicDir, fileName)
                    cacheFile.copyTo(dest, overwrite = true)
                    true
                } else {
                    false
                }
            }.getOrDefault(false)
            if (savedPublic) return t.downloadsLabel

            val appDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            if (appDir != null) {
                val dest = File(appDir, fileName)
                cacheFile.copyTo(dest, overwrite = true)
                return t.appDownloadsLabel
            }
            return t.appCacheLabel
        }
    }

    private fun formatEpochDay(epochDay: Long): String =
        LocalDate.ofEpochDay(epochDay).format(dateFmt)

    private fun monthLabel(epochDay: Long, t: ReportTexts): String {
        val m = LocalDate.ofEpochDay(epochDay).monthValue
        return t.months.getOrElse(m - 1) { "" }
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
            val data = prepareData(context, uiState, year, fieldId)
            val file = File(exportsDir(context), "${data.fileBaseName}.xlsx")
            val xlsxBytes = buildXlsxBytes(data)
            FileOutputStream(file).use { it.write(xlsxBytes) }
            val location = saveToDownloads(context, file, mime, data.t)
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
        val sheets = buildList {
            add(buildSummarySheet(data))
            if (!data.isSingleFarm) {
                add(buildIrrigationSheet(data))
                add(buildWorkSheet(data))
                add(buildTreatmentSheet(data))
            }
            if (data.hasFarmsInScope || data.feed.isNotEmpty()) {
                add(buildFeedSheet(data))
            }
            if (data.hasFarmsInScope || data.vet.isNotEmpty()) {
                add(buildVetSheet(data))
            }
            add(buildOtherExpensesSheet(data))
            if (!data.isSingleFarm) {
                add(buildHarvestSheet(data))
            }
            if (data.hasFarmsInScope || data.products.isNotEmpty()) {
                add(buildProductsSheet(data))
            }
            if (data.diaryNotes.isNotEmpty()) {
                add(buildDiarySheet(data))
            }
        }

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
        rows.add(listOf(XCell.Str("${data.t.annualReport} • ${data.year} • ${data.scopeLabel}", 8)))
        rows.add(emptyList())

        if (data.isSingleFarm) {
            rows.add(
                listOf(
                    XCell.Str(data.t.month, 2),
                    XCell.Str(data.t.feedLabel, 2),
                    XCell.Str(data.t.vetLabel, 2),
                    XCell.Str(data.t.otherExpenses, 2),
                    XCell.Str(data.t.revenueProducts, 2)
                )
            )
            val firstMonthRow = rows.size + 1
            for (m in 1..12) {
                val feedSum = data.feed
                    .filter { LocalDate.ofEpochDay(it.dateEpochDay).monthValue == m }
                    .fold(BigDecimal.ZERO) { a, r -> a.add(BigDecimal.valueOf(r.totalAmount)) }.toDouble()
                val vetSum = data.vet
                    .filter { LocalDate.ofEpochDay(it.dateEpochDay).monthValue == m }
                    .fold(BigDecimal.ZERO) { a, r -> a.add(BigDecimal.valueOf(r.totalAmount)) }.toDouble()
                val otherSum = data.otherExpenses
                    .filter { LocalDate.ofEpochDay(it.dateEpochDay).monthValue == m }
                    .fold(BigDecimal.ZERO) { a, r -> a.add(BigDecimal.valueOf(r.cost)) }.toDouble()
                val prodSum = data.products
                    .filter { LocalDate.ofEpochDay(it.dateEpochDay).monthValue == m }
                    .fold(BigDecimal.ZERO) { a, r -> a.add(BigDecimal.valueOf(r.totalAmount)) }.toDouble()
                val alt = (m % 2 == 0)
                val txtS = if (alt) 3 else 0
                val numS = if (alt) 6 else 5
                val expS = if (alt) 10 else 9
                rows.add(
                    listOf(
                        XCell.Str(data.t.months[m - 1], txtS),
                        XCell.Num(feedSum, expS),
                        XCell.Num(vetSum, expS),
                        XCell.Num(otherSum, expS),
                        XCell.Num(prodSum, numS)
                    )
                )
            }
            val lastMonthRow = rows.size
            rows.add(
                listOf(
                    XCell.Str(data.t.totalForYear, 4),
                    XCell.Formula("SUM(B$firstMonthRow:B$lastMonthRow)", 11),
                    XCell.Formula("SUM(C$firstMonthRow:C$lastMonthRow)", 11),
                    XCell.Formula("SUM(D$firstMonthRow:D$lastMonthRow)", 11),
                    XCell.Formula("SUM(E$firstMonthRow:E$lastMonthRow)", 7)
                )
            )
            val totalRow = rows.size
            rows.add(emptyList())
            rows.add(listOf(XCell.Str(data.t.finalResult, 2), XCell.Str(data.t.valueCol, 2)))
            rows.add(listOf(XCell.Str(data.t.totalExpensesAllLabel, 0), XCell.Formula("B$totalRow+C$totalRow+D$totalRow", 9)))
            val expRow = rows.size
            rows.add(listOf(XCell.Str(data.t.revenueProducts, 3), XCell.Formula("E$totalRow", 6)))
            val revRow = rows.size
            rows.add(listOf(XCell.Str(data.t.netResultLabel, 4), XCell.Formula("B$revRow-B$expRow", 7)))
            return XSheet(
                name = data.t.sheetSummary,
                colWidths = listOf(38.0, 16.0, 22.0, 16.0, 20.0),
                rows = rows
            )
        }

        val includeFarmCols = data.hasFarmsInScope || data.feed.isNotEmpty() || data.vet.isNotEmpty() || data.products.isNotEmpty()
        val header = mutableListOf(
            XCell.Str(data.t.month, 2),
            XCell.Str(data.t.irrHourMin, 2),
            XCell.Str(data.t.irrMin, 2),
            XCell.Str(data.t.works, 2),
            XCell.Str(data.t.treatment, 2)
        )
        if (includeFarmCols) {
            header.add(XCell.Str(data.t.feedLabel, 2))
            header.add(XCell.Str(data.t.vetLabel, 2))
        }
        header.add(XCell.Str(data.t.otherExpenses, 2))
        header.add(XCell.Str(data.t.revenueHarvest, 2))
        if (includeFarmCols) {
            header.add(XCell.Str(data.t.revenueProducts, 2))
        }
        rows.add(header)

        val firstMonthRow = rows.size + 1
        for (m in 1..12) {
            val irrMin = data.irrigation
                .filter { LocalDate.ofEpochDay(it.dateEpochDay).monthValue == m }
                .sumOf { it.durationHours * 60 + it.durationMinutes }
            val workSum = data.works
                .filter { LocalDate.ofEpochDay(it.dateEpochDay).monthValue == m }
                .fold(BigDecimal.ZERO) { a, r -> a.add(BigDecimal.valueOf(r.totalCost)) }.toDouble()
            val treatSum = data.treatments
                .filter { LocalDate.ofEpochDay(it.dateEpochDay).monthValue == m }
                .fold(BigDecimal.ZERO) { a, r -> a.add(BigDecimal.valueOf(r.cost)) }.toDouble()
            val feedSum = data.feed
                .filter { LocalDate.ofEpochDay(it.dateEpochDay).monthValue == m }
                .fold(BigDecimal.ZERO) { a, r -> a.add(BigDecimal.valueOf(r.totalAmount)) }.toDouble()
            val vetSum = data.vet
                .filter { LocalDate.ofEpochDay(it.dateEpochDay).monthValue == m }
                .fold(BigDecimal.ZERO) { a, r -> a.add(BigDecimal.valueOf(r.totalAmount)) }.toDouble()
            val otherSum = data.otherExpenses
                .filter { LocalDate.ofEpochDay(it.dateEpochDay).monthValue == m }
                .fold(BigDecimal.ZERO) { a, r -> a.add(BigDecimal.valueOf(r.cost)) }.toDouble()
            val harvSum = data.harvest
                .filter { LocalDate.ofEpochDay(it.saleDateEpochDay).monthValue == m }
                .fold(BigDecimal.ZERO) { a, r ->
                    r.effectiveItems().fold(a) { inner, itItem ->
                        inner.add(BigDecimal.valueOf(itItem.quantityKg).multiply(BigDecimal.valueOf(itItem.pricePerKg)))
                    }
                }.toDouble()
            val prodSum = data.products
                .filter { LocalDate.ofEpochDay(it.dateEpochDay).monthValue == m }
                .fold(BigDecimal.ZERO) { a, r -> a.add(BigDecimal.valueOf(r.totalAmount)) }.toDouble()

            val alt = (m % 2 == 0)
            val txtS = if (alt) 3 else 0
            val numS = if (alt) 6 else 5
            val expS = if (alt) 10 else 9
            val r = mutableListOf<XCell>(
                XCell.Str(data.t.months[m - 1], txtS),
                XCell.Str(formatDuration(irrMin), txtS),
                XCell.Num(irrMin.toDouble(), numS),
                XCell.Num(workSum, expS),
                XCell.Num(treatSum, expS)
            )
            if (includeFarmCols) {
                r.add(XCell.Num(feedSum, expS))
                r.add(XCell.Num(vetSum, expS))
            }
            r.add(XCell.Num(otherSum, expS))
            r.add(XCell.Num(harvSum, numS))
            if (includeFarmCols) {
                r.add(XCell.Num(prodSum, numS))
            }
            rows.add(r)
        }
        val lastMonthRow = rows.size
        val totalIrrMin = data.irrigation.sumOf { it.durationHours * 60 + it.durationMinutes }
        if (includeFarmCols) {
            rows.add(
                listOf(
                    XCell.Str(data.t.totalForYear, 4),
                    XCell.Str(formatDuration(totalIrrMin), 4),
                    XCell.Formula("SUM(C$firstMonthRow:C$lastMonthRow)", 7),
                    XCell.Formula("SUM(D$firstMonthRow:D$lastMonthRow)", 11),
                    XCell.Formula("SUM(E$firstMonthRow:E$lastMonthRow)", 11),
                    XCell.Formula("SUM(F$firstMonthRow:F$lastMonthRow)", 11),
                    XCell.Formula("SUM(G$firstMonthRow:G$lastMonthRow)", 11),
                    XCell.Formula("SUM(H$firstMonthRow:H$lastMonthRow)", 11),
                    XCell.Formula("SUM(I$firstMonthRow:I$lastMonthRow)", 7),
                    XCell.Formula("SUM(J$firstMonthRow:J$lastMonthRow)", 7)
                )
            )
            val totalRow = rows.size
            rows.add(emptyList())
            rows.add(listOf(XCell.Str(data.t.finalResult, 2), XCell.Str(data.t.valueCol, 2)))
            rows.add(listOf(XCell.Str(data.t.totalExpensesAllLabel, 0), XCell.Formula("D$totalRow+E$totalRow+F$totalRow+G$totalRow+H$totalRow", 9)))
            val expRow = rows.size
            rows.add(listOf(XCell.Str(data.t.revenueTotal, 3), XCell.Formula("I$totalRow+J$totalRow", 6)))
            val revRow = rows.size
            rows.add(listOf(XCell.Str(data.t.netResultLabel, 4), XCell.Formula("B$revRow-B$expRow", 7)))
            return XSheet(
                name = data.t.sheetSummary,
                colWidths = listOf(38.0, 14.0, 12.0, 14.0, 18.0, 14.0, 18.0, 15.0, 17.0, 17.0),
                rows = rows
            )
        } else {
            rows.add(
                listOf(
                    XCell.Str(data.t.totalForYear, 4),
                    XCell.Str(formatDuration(totalIrrMin), 4),
                    XCell.Formula("SUM(C$firstMonthRow:C$lastMonthRow)", 7),
                    XCell.Formula("SUM(D$firstMonthRow:D$lastMonthRow)", 11),
                    XCell.Formula("SUM(E$firstMonthRow:E$lastMonthRow)", 11),
                    XCell.Formula("SUM(F$firstMonthRow:F$lastMonthRow)", 11),
                    XCell.Formula("SUM(G$firstMonthRow:G$lastMonthRow)", 7)
                )
            )
            val totalRow = rows.size
            rows.add(emptyList())
            rows.add(listOf(XCell.Str(data.t.finalResult, 2), XCell.Str(data.t.valueCol, 2)))
            rows.add(listOf(XCell.Str(data.t.totalExpensesFormulaLabel, 0), XCell.Formula("D$totalRow+E$totalRow+F$totalRow", 9)))
            val expRow = rows.size
            rows.add(listOf(XCell.Str(data.t.revenueHarvest, 3), XCell.Formula("G$totalRow", 6)))
            val revRow = rows.size
            rows.add(listOf(XCell.Str(data.t.netResultLabel, 4), XCell.Formula("B$revRow-B$expRow", 7)))
            return XSheet(
                name = data.t.sheetSummary,
                colWidths = listOf(42.0, 15.0, 13.0, 15.0, 20.0, 16.0, 18.0),
                rows = rows
            )
        }
    }

    private fun buildIrrigationSheet(data: ExportData): XSheet {
        val rows = mutableListOf<List<XCell>>()
        rows.add(listOf(XCell.Str("${data.t.sheetIrrigation} • ${data.year} • ${data.scopeLabel}", 1)))
        rows.add(
            listOf(
                XCell.Str(data.t.date, 2),
                XCell.Str(data.t.month, 2),
                XCell.Str(data.t.plot, 2),
                XCell.Str(data.t.durationHourMin, 2),
                XCell.Str(data.t.totalMinutes, 2)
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
                    XCell.Str(monthLabel(r.dateEpochDay, data.t), txtS),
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
                XCell.Str(data.t.total, 4),
                XCell.Str("", 4),
                XCell.Str("", 4),
                XCell.Str(formatDuration(totalMin), 4),
                if (data.irrigation.isEmpty()) XCell.Num(0.0, 7) else XCell.Formula("SUM(E$firstRow:E$lastRow)", 7)
            )
        )
        return XSheet(data.t.sheetIrrigation, listOf(14.0, 14.0, 22.0, 20.0, 14.0), rows)
    }

    private fun buildWorkSheet(data: ExportData): XSheet {
        val rows = mutableListOf<List<XCell>>()
        rows.add(listOf(XCell.Str("${data.t.sheetWorks} • ${data.year} • ${data.scopeLabel}", 1)))
        rows.add(
            listOf(
                XCell.Str(data.t.date, 2),
                XCell.Str(data.t.month, 2),
                XCell.Str(data.t.plot, 2),
                XCell.Str(data.t.workType, 2),
                XCell.Str(data.t.cost, 2),
                XCell.Str(data.t.notes, 2)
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
                    XCell.Str(monthLabel(r.dateEpochDay, data.t), txtS),
                    XCell.Str(data.fieldNames[r.fieldId] ?: "", txtS),
                    XCell.Str(r.workType, txtS),
                    XCell.Num(r.totalCost, if (alt) 10 else 9),
                    XCell.Str(r.note, txtS)
                )
            )
        }
        val lastRow = rows.size
        rows.add(
            listOf(
                XCell.Str(data.t.total, 4),
                XCell.Str("", 4),
                XCell.Str("", 4),
                XCell.Str("", 4),
                if (data.works.isEmpty()) XCell.Num(0.0, 11) else XCell.Formula("SUM(E$firstRow:E$lastRow)", 11),
                XCell.Str("", 4)
            )
        )
        return XSheet(data.t.sheetWorks, listOf(14.0, 14.0, 22.0, 26.0, 14.0, 28.0), rows)
    }

    private fun buildTreatmentSheet(data: ExportData): XSheet {
        val rows = mutableListOf<List<XCell>>()
        rows.add(listOf(XCell.Str("${data.t.sheetTreatment} • ${data.year} • ${data.scopeLabel}", 1)))
        rows.add(
            listOf(
                XCell.Str(data.t.date, 2),
                XCell.Str(data.t.month, 2),
                XCell.Str(data.t.plot, 2),
                XCell.Str(data.t.type, 2),
                XCell.Str(data.t.name, 2),
                XCell.Str(data.t.qty, 2),
                XCell.Str(data.t.unit, 2),
                XCell.Str(data.t.cost, 2),
                XCell.Str(data.t.notes, 2)
            )
        )
        val firstRow = rows.size + 1
        var rowIdx = 0
        data.treatments.forEach { r ->
            val typeLabel = if (r.type == TreatmentFertilizerType.FERTILIZER.name) data.t.typeFertilizer else data.t.typeProtection
            r.effectiveItems().forEach { item ->
                val alt = rowIdx % 2 == 1
                rowIdx++
                val txtS = if (alt) 3 else 0
                val numS = if (alt) 6 else 5
                val unitLabel = if (item.unit == MeasurementUnit.KILOGRAMS.name) data.t.unitKg else data.t.unitL
                rows.add(
                    listOf(
                        XCell.Str(formatEpochDay(r.dateEpochDay), txtS),
                        XCell.Str(monthLabel(r.dateEpochDay, data.t), txtS),
                        XCell.Str(data.fieldNames[r.fieldId] ?: "", txtS),
                        XCell.Str(typeLabel, txtS),
                        XCell.Str(item.productName, txtS),
                        XCell.Num(item.quantity, numS),
                        XCell.Str(unitLabel, txtS),
                        XCell.Num(item.cost, if (alt) 10 else 9),
                        XCell.Str(r.note, txtS)
                    )
                )
            }
        }
        val lastRow = rows.size
        rows.add(
            listOf(
                XCell.Str(data.t.totalProtection, 3), XCell.Str("", 3), XCell.Str("", 3),
                XCell.Str("", 3), XCell.Str("", 3), XCell.Str("", 3), XCell.Str("", 3),
                if (data.treatments.isEmpty()) XCell.Num(0.0, 10)
                else XCell.Formula("SUMIF(D$firstRow:D$lastRow,\"${data.t.typeProtection}\",H$firstRow:H$lastRow)", 10),
                XCell.Str("", 3)
            )
        )
        rows.add(
            listOf(
                XCell.Str(data.t.totalFertilizer, 3), XCell.Str("", 3), XCell.Str("", 3),
                XCell.Str("", 3), XCell.Str("", 3), XCell.Str("", 3), XCell.Str("", 3),
                if (data.treatments.isEmpty()) XCell.Num(0.0, 10)
                else XCell.Formula("SUMIF(D$firstRow:D$lastRow,\"${data.t.typeFertilizer}\",H$firstRow:H$lastRow)", 10),
                XCell.Str("", 3)
            )
        )
        rows.add(
            listOf(
                XCell.Str(data.t.totalAll, 4), XCell.Str("", 4), XCell.Str("", 4),
                XCell.Str("", 4), XCell.Str("", 4), XCell.Str("", 4), XCell.Str("", 4),
                if (data.treatments.isEmpty()) XCell.Num(0.0, 11)
                else XCell.Formula("SUM(H$firstRow:H$lastRow)", 11),
                XCell.Str("", 4)
            )
        )
        return XSheet(data.t.sheetTreatment, listOf(14.0, 14.0, 20.0, 13.0, 24.0, 10.0, 7.0, 14.0, 26.0), rows)
    }

    private fun buildOtherExpensesSheet(data: ExportData): XSheet {
        val rows = mutableListOf<List<XCell>>()
        rows.add(listOf(XCell.Str("${data.t.sheetOther} • ${data.year} • ${data.scopeLabel}", 1)))
        rows.add(
            listOf(
                XCell.Str(data.t.date, 2),
                XCell.Str(data.t.month, 2),
                XCell.Str(data.t.plot, 2),
                XCell.Str(data.t.name, 2),
                XCell.Str(data.t.cost, 2),
                XCell.Str(data.t.notes, 2)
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
                    XCell.Str(monthLabel(r.dateEpochDay, data.t), txtS),
                    XCell.Str(data.fieldNames[r.fieldId] ?: "", txtS),
                    XCell.Str(r.title, txtS),
                    XCell.Num(r.cost, if (alt) 10 else 9),
                    XCell.Str(r.note, txtS)
                )
            )
        }
        val lastRow = rows.size
        rows.add(
            listOf(
                XCell.Str(data.t.total, 4),
                XCell.Str("", 4),
                XCell.Str("", 4),
                XCell.Str("", 4),
                if (data.otherExpenses.isEmpty()) XCell.Num(0.0, 11) else XCell.Formula("SUM(E$firstRow:E$lastRow)", 11),
                XCell.Str("", 4)
            )
        )
        return XSheet(data.t.sheetOther, listOf(14.0, 14.0, 22.0, 26.0, 14.0, 28.0), rows)
    }

    private fun buildHarvestSheet(data: ExportData): XSheet {
        val rows = mutableListOf<List<XCell>>()
        rows.add(listOf(XCell.Str("${data.t.harvestSalesTitle} • ${data.year} • ${data.scopeLabel}", 1)))
        rows.add(
            listOf(
                XCell.Str(data.t.date, 2),
                XCell.Str(data.t.month, 2),
                XCell.Str(data.t.plot, 2),
                XCell.Str(data.t.product, 2),
                XCell.Str(data.t.qtyKg, 2),
                XCell.Str(data.t.pricePerKg, 2),
                XCell.Str(data.t.amount, 2),
                XCell.Str(data.t.notes, 2)
            )
        )
        val firstRow = rows.size + 1
        var rowCounter = 0
        data.harvest.forEach { r ->
            r.effectiveItems().forEach { item ->
                val alt = rowCounter % 2 == 1
                val txtS = if (alt) 3 else 0
                val numS = if (alt) 6 else 5
                val rowNum = firstRow + rowCounter
                rows.add(
                    listOf(
                        XCell.Str(formatEpochDay(r.saleDateEpochDay), txtS),
                        XCell.Str(monthLabel(r.saleDateEpochDay, data.t), txtS),
                        XCell.Str(data.fieldNames[r.fieldId] ?: "", txtS),
                        XCell.Str(item.productName, txtS),
                        XCell.Num(item.quantityKg, numS),
                        XCell.Num(item.pricePerKg, numS),
                        XCell.Formula("E$rowNum*F$rowNum", numS),
                        XCell.Str(r.note, txtS)
                    )
                )
                rowCounter++
            }
        }
        val lastRow = rows.size
        // Намеренно не суммируем килограммы разных культур — только общую выручку!
        rows.add(
            listOf(
                XCell.Str(data.t.totalRevenue, 4),
                XCell.Str("", 4),
                XCell.Str("", 4),
                XCell.Str("", 4),
                XCell.Str("—", 4),
                XCell.Str("", 4),
                if (data.harvest.isEmpty()) XCell.Num(0.0, 7) else XCell.Formula("SUM(G$firstRow:G$lastRow)", 7),
                XCell.Str("", 4)
            )
        )
        return XSheet(data.t.sheetHarvest, listOf(14.0, 14.0, 20.0, 22.0, 13.0, 14.0, 15.0, 26.0), rows)
    }

    private fun buildFeedSheet(data: ExportData): XSheet {
        val rows = mutableListOf<List<XCell>>()
        rows.add(listOf(XCell.Str("${data.t.feedLabel} • ${data.year} • ${data.scopeLabel}", 1)))
        rows.add(
            listOf(
                XCell.Str(data.t.date, 2),
                XCell.Str(data.t.month, 2),
                XCell.Str(data.t.farmLabel, 2),
                XCell.Str(data.t.feedNameCol, 2),
                XCell.Str(data.t.qty, 2),
                XCell.Str(data.t.pricePerUnit, 2),
                XCell.Str(data.t.unit, 2),
                XCell.Str(data.t.amount, 2),
                XCell.Str(data.t.notes, 2)
            )
        )
        val firstRow = rows.size + 1
        var rowCounter = 0
        data.feed.forEach { r ->
            r.items.forEach { item ->
                val alt = rowCounter % 2 == 1
                val txtS = if (alt) 3 else 0
                val numS = if (alt) 6 else 5
                val expS = if (alt) 10 else 9
                val rowNum = firstRow + rowCounter
                rows.add(
                    listOf(
                        XCell.Str(formatEpochDay(r.dateEpochDay), txtS),
                        XCell.Str(monthLabel(r.dateEpochDay, data.t), txtS),
                        XCell.Str(data.fieldNames[r.fieldId] ?: "", txtS),
                        XCell.Str(item.feedName, txtS),
                        XCell.Num(item.quantity, numS),
                        XCell.Num(item.pricePerUnit, numS),
                        XCell.Str(feedUnitText(item.unit, data.t), txtS),
                        XCell.Formula("E$rowNum*F$rowNum", expS),
                        XCell.Str(r.note, txtS)
                    )
                )
                rowCounter++
            }
        }
        val lastRow = rows.size
        rows.add(
            listOf(
                XCell.Str(data.t.total, 4),
                XCell.Str("", 4),
                XCell.Str("", 4),
                XCell.Str("", 4),
                XCell.Str("", 4),
                XCell.Str("", 4),
                XCell.Str("", 4),
                if (rowCounter == 0) XCell.Num(0.0, 11) else XCell.Formula("SUM(H$firstRow:H$lastRow)", 11),
                XCell.Str("", 4)
            )
        )
        return XSheet(data.t.feedLabel, listOf(14.0, 14.0, 20.0, 24.0, 11.0, 13.0, 10.0, 15.0, 26.0), rows)
    }

    private fun buildVetSheet(data: ExportData): XSheet {
        val rows = mutableListOf<List<XCell>>()
        rows.add(listOf(XCell.Str("${data.t.vetLabel} • ${data.year} • ${data.scopeLabel}", 1)))
        rows.add(
            listOf(
                XCell.Str(data.t.date, 2),
                XCell.Str(data.t.month, 2),
                XCell.Str(data.t.farmLabel, 2),
                XCell.Str(data.t.vetServiceCol, 2),
                XCell.Str(data.t.cost, 2),
                XCell.Str(data.t.notes, 2)
            )
        )
        val firstRow = rows.size + 1
        var rowCounter = 0
        data.vet.forEach { r ->
            r.items.forEach { item ->
                val alt = rowCounter % 2 == 1
                val txtS = if (alt) 3 else 0
                val expS = if (alt) 10 else 9
                rows.add(
                    listOf(
                        XCell.Str(formatEpochDay(r.dateEpochDay), txtS),
                        XCell.Str(monthLabel(r.dateEpochDay, data.t), txtS),
                        XCell.Str(data.fieldNames[r.fieldId] ?: "", txtS),
                        XCell.Str(item.productName, txtS),
                        XCell.Num(item.cost, expS),
                        XCell.Str(r.note, txtS)
                    )
                )
                rowCounter++
            }
        }
        val lastRow = rows.size
        rows.add(
            listOf(
                XCell.Str(data.t.total, 4),
                XCell.Str("", 4),
                XCell.Str("", 4),
                XCell.Str("", 4),
                if (rowCounter == 0) XCell.Num(0.0, 11) else XCell.Formula("SUM(E$firstRow:E$lastRow)", 11),
                XCell.Str("", 4)
            )
        )
        return XSheet(data.t.vetLabel.take(31), listOf(14.0, 14.0, 20.0, 28.0, 14.0, 26.0), rows)
    }

    private fun buildDiarySheet(data: ExportData): XSheet {
        val rows = mutableListOf<List<XCell>>()
        rows.add(listOf(XCell.Str("${data.t.diarySectionTitle} — ${data.year}", 1)))
        rows.add(listOf(XCell.Str(data.scopeLabel, 8)))
        rows.add(emptyList())
        rows.add(
            listOf(
                XCell.Str(data.t.date, 2),
                XCell.Str(data.t.diaryColTitle, 2),
                XCell.Str(data.t.diaryColNote, 2)
            )
        )
        data.diaryNotes.forEachIndexed { idx, n ->
            val st = if (idx % 2 == 1) 3 else 0
            val noteTitle = n.title.ifBlank { "${data.t.diaryNoteFallback} ${idx + 1}" }
            rows.add(
                listOf(
                    XCell.Str(formatEpochDay(n.dateEpochDay), st),
                    XCell.Str(noteTitle, st),
                    XCell.Str(n.text, st)
                )
            )
        }
        return XSheet(
            name = data.t.diarySheetName.take(31),
            colWidths = listOf(14.0, 24.0, 64.0),
            rows = rows
        )
    }

    private fun buildProductsSheet(data: ExportData): XSheet {
        val rows = mutableListOf<List<XCell>>()
        rows.add(listOf(XCell.Str("${data.t.productsLabel} • ${data.year} • ${data.scopeLabel}", 1)))
        rows.add(
            listOf(
                XCell.Str(data.t.date, 2),
                XCell.Str(data.t.month, 2),
                XCell.Str(data.t.farmLabel, 2),
                XCell.Str(data.t.productNameCol, 2),
                XCell.Str(data.t.qty, 2),
                XCell.Str(data.t.pricePerUnit, 2),
                XCell.Str(data.t.unit, 2),
                XCell.Str(data.t.amount, 2),
                XCell.Str(data.t.notes, 2)
            )
        )
        val firstRow = rows.size + 1
        var rowCounter = 0
        data.products.forEach { r ->
            r.items.forEach { item ->
                val alt = rowCounter % 2 == 1
                val txtS = if (alt) 3 else 0
                val numS = if (alt) 6 else 5
                val rowNum = firstRow + rowCounter
                rows.add(
                    listOf(
                        XCell.Str(formatEpochDay(r.dateEpochDay), txtS),
                        XCell.Str(monthLabel(r.dateEpochDay, data.t), txtS),
                        XCell.Str(data.fieldNames[r.fieldId] ?: "", txtS),
                        XCell.Str(item.productName, txtS),
                        XCell.Num(item.quantity, numS),
                        XCell.Num(item.pricePerUnit, numS),
                        XCell.Str(productUnitText(item.unit, data.t), txtS),
                        XCell.Formula("E$rowNum*F$rowNum", numS),
                        XCell.Str(r.note, txtS)
                    )
                )
                rowCounter++
            }
        }
        val lastRow = rows.size
        rows.add(
            listOf(
                XCell.Str(data.t.totalRevenue, 4),
                XCell.Str("", 4),
                XCell.Str("", 4),
                XCell.Str("", 4),
                XCell.Str("—", 4),
                XCell.Str("", 4),
                XCell.Str("", 4),
                if (rowCounter == 0) XCell.Num(0.0, 7) else XCell.Formula("SUM(H$firstRow:H$lastRow)", 7),
                XCell.Str("", 4)
            )
        )
        return XSheet(data.t.productsLabel.take(31), listOf(14.0, 14.0, 20.0, 24.0, 11.0, 13.0, 10.0, 15.0, 26.0), rows)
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
  <fonts count="7">
    <font><sz val="11"/><color rgb="FF233026"/><name val="Calibri"/></font>
    <font><b/><sz val="14"/><color rgb="FF174F2B"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><color rgb="FF174F2B"/><name val="Calibri"/></font>
    <font><sz val="10"/><color rgb="FF647066"/><name val="Calibri"/></font>
    <font><sz val="11"/><color rgb="FFC62828"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><color rgb="FFC62828"/><name val="Calibri"/></font>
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
  <cellXfs count="12">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="1" applyBorder="1" applyAlignment="1"><alignment vertical="center" wrapText="1"/></xf>
    <xf numFmtId="0" fontId="1" fillId="0" borderId="0" applyFont="1"/>
    <xf numFmtId="0" fontId="2" fillId="2" borderId="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center" wrapText="1"/></xf>
    <xf numFmtId="0" fontId="0" fillId="3" borderId="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment vertical="center" wrapText="1"/></xf>
    <xf numFmtId="0" fontId="3" fillId="3" borderId="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment vertical="center"/></xf>
    <xf numFmtId="164" fontId="0" fillId="0" borderId="1" applyNumberFormat="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="164" fontId="0" fillId="3" borderId="1" applyNumberFormat="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="164" fontId="3" fillId="3" borderId="1" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="0" fontId="4" fillId="0" borderId="0" applyFont="1"/>
    <xf numFmtId="164" fontId="5" fillId="0" borderId="1" applyNumberFormat="1" applyFont="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="164" fontId="5" fillId="3" borderId="1" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="164" fontId="6" fillId="3" borderId="1" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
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
            val data = prepareData(context, uiState, year, fieldId)
            val file = File(exportsDir(context), "${data.fileBaseName}.pdf")

            val pageWidth = 595 // A4 points
            val pageHeight = 842
            val margin = 36f
            val contentWidth = pageWidth - margin * 2

            val pdf = PdfDocument()
            try {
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
            val redPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#C62828")
                textSize = 9.5f
            }
            val redBoldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#C62828")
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
                    canvas.drawText("ADIL FARM • ${data.year} • ${data.t.pageLabel} $pageNum", pageWidth / 2f, pageHeight - 16f, subPaint)
                    subPaint.textAlign = Paint.Align.LEFT
                    pdf.finishPage(page)
                    pageNum++
                    page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                    canvas = page.canvas
                    y = margin + 10f
                }
            }

            fun wrapCellText(text: String, maxWidth: Float, paint: Paint): List<String> {
                val safeWidth = maxWidth.coerceAtLeast(16f)
                val result = mutableListOf<String>()
                text.split("\n").forEach { paragraph ->
                    if (paragraph.isBlank()) {
                        result.add("")
                        return@forEach
                    }
                    val words = paragraph.split(Regex("\\s+")).filter { it.isNotEmpty() }
                    var line = ""
                    for (word in words) {
                        val candidate = if (line.isEmpty()) word else "$line $word"
                        if (paint.measureText(candidate) <= safeWidth) {
                            line = candidate
                        } else {
                            if (line.isNotEmpty()) {
                                result.add(line)
                                line = ""
                            }
                            if (paint.measureText(word) <= safeWidth) {
                                line = word
                            } else {
                                var chunk = ""
                                for (ch in word) {
                                    val test = chunk + ch
                                    if (chunk.isNotEmpty() && paint.measureText(test) > safeWidth) {
                                        result.add(chunk)
                                        chunk = ch.toString()
                                    } else {
                                        chunk = test
                                    }
                                }
                                line = chunk
                            }
                        }
                    }
                    if (line.isNotEmpty()) result.add(line)
                }
                return if (result.isEmpty()) listOf("") else result
            }

            fun drawRow(cols: List<Pair<String, Float>>, bg: Paint?, paint: Paint, rowH: Float = 18f, lastColPaint: Paint? = null) {
                val lineHeight = 11.5f
                val wrappedCols = cols.mapIndexed { idx, (txt, w) ->
                    val p = if (lastColPaint != null && idx == cols.lastIndex) lastColPaint else paint
                    Triple(wrapCellText(txt, w - 8f, p), w, p)
                }
                val maxLines = wrappedCols.maxOfOrNull { it.first.size } ?: 1
                val actualRowH = if (maxLines <= 1) rowH else (maxLines * lineHeight + 7f).coerceAtLeast(rowH)
                newPageIfNeeded(actualRowH + 4f)
                bg?.let { canvas.drawRect(margin, y, margin + contentWidth, y + actualRowH, it) }
                var x = margin + 6f
                wrappedCols.forEach { (lines, w, p) ->
                    if (lines.size == 1) {
                        canvas.drawText(lines[0], x, y + actualRowH - 5.5f, p)
                    } else {
                        var lineY = y + 12f
                        lines.forEach { line ->
                            canvas.drawText(line, x, lineY, p)
                            lineY += lineHeight
                        }
                    }
                    x += w
                }
                y += actualRowH
            }

            // Header
            canvas.drawText("ADIL FARM — Agro Manager", margin, y + 12f, titlePaint)
            y += 22f
            canvas.drawText("${data.t.annualReport} • ${data.year} • ${data.scopeLabel}", margin, y + 6f, subPaint)
            y += 14f
            canvas.drawLine(margin, y, margin + contentWidth, y, linePaint)
            y += 16f

            // Finance summary
            val workTotal = data.works.fold(BigDecimal.ZERO) { a, r -> a.add(BigDecimal.valueOf(r.totalCost)) }.toDouble()
            val treatTotal = data.treatments.fold(BigDecimal.ZERO) { a, r -> a.add(BigDecimal.valueOf(r.cost)) }.toDouble()
            val feedTotal = data.feed.fold(BigDecimal.ZERO) { a, r -> a.add(BigDecimal.valueOf(r.totalAmount)) }.toDouble()
            val vetTotal = data.vet.fold(BigDecimal.ZERO) { a, r -> a.add(BigDecimal.valueOf(r.totalAmount)) }.toDouble()
            val otherTotal = data.otherExpenses.fold(BigDecimal.ZERO) { a, r -> a.add(BigDecimal.valueOf(r.cost)) }.toDouble()
            val totalExp = workTotal + treatTotal + feedTotal + vetTotal + otherTotal
            val harvestTotal = data.harvest.fold(BigDecimal.ZERO) { a, r ->
                r.effectiveItems().fold(a) { inner, itItem ->
                    inner.add(BigDecimal.valueOf(itItem.quantityKg).multiply(BigDecimal.valueOf(itItem.pricePerKg)))
                }
            }.toDouble()
            val productsTotal = data.products.fold(BigDecimal.ZERO) { a, r -> a.add(BigDecimal.valueOf(r.totalAmount)) }.toDouble()
            val totalIncome = harvestTotal + productsTotal
            val net = totalIncome - totalExp

            canvas.drawText(data.t.pdfSec1Finance, margin, y + 8f, sectionPaint)
            y += 14f
            drawRow(listOf(data.t.indicatorCol to contentWidth * 0.65f, data.t.amount to contentWidth * 0.35f), fillHeader, headerTextPaint)
            var sumRowIdx = 0
            fun nextBg(): Paint? = if ((sumRowIdx++) % 2 == 1) fillAlt else null

            if (!data.isSingleFarm) {
                drawRow(listOf(data.t.revenueHarvest to contentWidth * 0.65f, formatNum(harvestTotal) to contentWidth * 0.35f), nextBg(), textPaint)
            }
            if (data.isSingleFarm || productsTotal > 0.0) {
                drawRow(listOf(data.t.revenueProducts to contentWidth * 0.65f, formatNum(productsTotal) to contentWidth * 0.35f), nextBg(), textPaint)
            }
            if (!data.isSingleFarm && productsTotal > 0.0) {
                drawRow(listOf(data.t.revenueTotal to contentWidth * 0.65f, formatNum(totalIncome) to contentWidth * 0.35f), nextBg(), boldPaint)
            }
            if (!data.isSingleFarm) {
                drawRow(listOf(data.t.works to contentWidth * 0.65f, formatNum(workTotal) to contentWidth * 0.35f), nextBg(), textPaint, lastColPaint = redPaint)
                drawRow(listOf(data.t.treatment to contentWidth * 0.65f, formatNum(treatTotal) to contentWidth * 0.35f), nextBg(), textPaint, lastColPaint = redPaint)
            }
            if (data.isSingleFarm || feedTotal > 0.0) {
                drawRow(listOf(data.t.feedLabel to contentWidth * 0.65f, formatNum(feedTotal) to contentWidth * 0.35f), nextBg(), textPaint, lastColPaint = redPaint)
            }
            if (data.isSingleFarm || vetTotal > 0.0) {
                drawRow(listOf(data.t.vetLabel to contentWidth * 0.65f, formatNum(vetTotal) to contentWidth * 0.35f), nextBg(), textPaint, lastColPaint = redPaint)
            }
            drawRow(listOf(data.t.otherExpenses to contentWidth * 0.65f, formatNum(otherTotal) to contentWidth * 0.35f), nextBg(), textPaint, lastColPaint = redPaint)
            drawRow(listOf(data.t.totalExpensesLabel to contentWidth * 0.65f, formatNum(totalExp) to contentWidth * 0.35f), nextBg(), boldPaint, lastColPaint = redBoldPaint)
            drawRow(listOf(data.t.netResultLabel to contentWidth * 0.65f, formatNum(net) to contentWidth * 0.35f), nextBg(), boldPaint, lastColPaint = if (net < 0) redBoldPaint else null)
            y += 14f

            // Irrigation summary & dates (omitted for Farm)
            if (!data.isSingleFarm) {
                newPageIfNeeded(60f)
                val totalIrrMin = data.irrigation.sumOf { it.durationHours * 60 + it.durationMinutes }
                canvas.drawText(data.t.pdfSec2Irr, margin, y + 8f, sectionPaint)
                y += 14f
                drawRow(listOf(data.t.totalIrrYear to contentWidth * 0.65f, formatDuration(totalIrrMin) to contentWidth * 0.35f), fillBlue, boldPaint)
                if (data.irrigation.isNotEmpty()) {
                    drawRow(
                        listOf(data.t.date to contentWidth * 0.22f, data.t.plot to contentWidth * 0.50f, data.t.durationShort to contentWidth * 0.28f),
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
            }

            // Work details
            if (data.works.isNotEmpty()) {
                newPageIfNeeded(48f)
                canvas.drawText(data.t.pdfSec3Works, margin, y + 8f, sectionPaint)
                y += 14f
                drawRow(
                    listOf(data.t.date to contentWidth * 0.17f, data.t.plot to contentWidth * 0.25f, data.t.workShort to contentWidth * 0.38f, data.t.cost to contentWidth * 0.20f),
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
                        if (i % 2 == 1) fillAlt else null, textPaint, lastColPaint = redPaint
                    )
                }
                y += 14f
            }

            // Treatment & Fertilizer details
            if (data.treatments.isNotEmpty()) {
                newPageIfNeeded(48f)
                canvas.drawText(data.t.pdfSec4Treat, margin, y + 8f, sectionPaint)
                y += 14f
                drawRow(
                    listOf(data.t.date to contentWidth * 0.16f, data.t.type to contentWidth * 0.16f, data.t.name to contentWidth * 0.34f, data.t.qty to contentWidth * 0.15f, data.t.amount to contentWidth * 0.19f),
                    fillHeader, headerTextPaint
                )
                var pdfTreatIdx = 0
                data.treatments.forEach { r ->
                    val tLabel = if (r.type == TreatmentFertilizerType.FERTILIZER.name) data.t.typeFertilizer else data.t.typeProtection
                    r.effectiveItems().forEach { item ->
                        val uLabel = if (item.unit == MeasurementUnit.KILOGRAMS.name) data.t.unitKg else data.t.unitL
                        val alt = pdfTreatIdx % 2 == 1
                        pdfTreatIdx++
                        drawRow(
                            listOf(
                                formatEpochDay(r.dateEpochDay) to contentWidth * 0.16f,
                                tLabel to contentWidth * 0.16f,
                                item.productName to contentWidth * 0.34f,
                                "${formatNum(item.quantity)} $uLabel" to contentWidth * 0.15f,
                                formatNum(item.cost) to contentWidth * 0.19f
                            ),
                            if (alt) fillAlt else null, textPaint, lastColPaint = redPaint
                        )
                    }
                }
                y += 14f
            }

            // Other expenses details
            if (data.otherExpenses.isNotEmpty()) {
                newPageIfNeeded(48f)
                canvas.drawText(data.t.pdfSec5Other, margin, y + 8f, sectionPaint)
                y += 14f
                drawRow(
                    listOf(data.t.date to contentWidth * 0.17f, data.t.plot to contentWidth * 0.25f, data.t.name to contentWidth * 0.38f, data.t.cost to contentWidth * 0.20f),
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
                        if (i % 2 == 1) fillAlt else null, textPaint, lastColPaint = redPaint
                    )
                }
                y += 14f
            }

            // Harvest sales details
            if (data.harvest.isNotEmpty()) {
                newPageIfNeeded(48f)
                canvas.drawText(data.t.pdfSec6Harvest, margin, y + 8f, sectionPaint)
                y += 14f
                drawRow(
                    listOf(data.t.date to contentWidth * 0.16f, data.t.product to contentWidth * 0.30f, data.t.kgShort to contentWidth * 0.15f, data.t.priceKgShort to contentWidth * 0.17f, data.t.amount to contentWidth * 0.22f),
                    fillHeader, headerTextPaint
                )
                var pdfRowIdx = 0
                data.harvest.forEach { r ->
                    r.effectiveItems().forEach { item ->
                        drawRow(
                            listOf(
                                formatEpochDay(r.saleDateEpochDay) to contentWidth * 0.16f,
                                item.productName to contentWidth * 0.30f,
                                formatNum(item.quantityKg) to contentWidth * 0.15f,
                                formatNum(item.pricePerKg) to contentWidth * 0.17f,
                                formatNum(item.totalAmount) to contentWidth * 0.22f
                            ),
                            if (pdfRowIdx % 2 == 1) fillAlt else null, textPaint
                        )
                        pdfRowIdx++
                    }
                }
            }

            // Feed details
            if (data.feed.isNotEmpty()) {
                newPageIfNeeded(48f)
                canvas.drawText(data.t.feedLabel, margin, y + 8f, sectionPaint)
                y += 14f
                drawRow(
                    listOf(data.t.date to contentWidth * 0.16f, data.t.farmLabel to contentWidth * 0.20f, data.t.feedNameCol to contentWidth * 0.26f, data.t.qty to contentWidth * 0.18f, data.t.amount to contentWidth * 0.20f),
                    fillHeader, headerTextPaint
                )
                var feedRowIdx = 0
                data.feed.forEach { r ->
                    r.items.forEach { item ->
                        drawRow(
                            listOf(
                                formatEpochDay(r.dateEpochDay) to contentWidth * 0.16f,
                                (data.fieldNames[r.fieldId] ?: "") to contentWidth * 0.20f,
                                item.feedName to contentWidth * 0.26f,
                                "${formatNum(item.quantity)} ${feedUnitText(item.unit, data.t)}" to contentWidth * 0.18f,
                                formatNum(item.totalAmount) to contentWidth * 0.20f
                            ),
                            if (feedRowIdx % 2 == 1) fillAlt else null, textPaint, lastColPaint = redPaint
                        )
                        feedRowIdx++
                    }
                }
                y += 14f
            }

            // Vet details
            if (data.vet.isNotEmpty()) {
                newPageIfNeeded(48f)
                canvas.drawText(data.t.vetLabel, margin, y + 8f, sectionPaint)
                y += 14f
                drawRow(
                    listOf(data.t.date to contentWidth * 0.17f, data.t.farmLabel to contentWidth * 0.25f, data.t.vetServiceCol to contentWidth * 0.38f, data.t.cost to contentWidth * 0.20f),
                    fillHeader, headerTextPaint
                )
                var vetRowIdx = 0
                data.vet.forEach { r ->
                    r.items.forEach { item ->
                        drawRow(
                            listOf(
                                formatEpochDay(r.dateEpochDay) to contentWidth * 0.17f,
                                (data.fieldNames[r.fieldId] ?: "") to contentWidth * 0.25f,
                                item.productName to contentWidth * 0.38f,
                                formatNum(item.cost) to contentWidth * 0.20f
                            ),
                            if (vetRowIdx % 2 == 1) fillAlt else null, textPaint, lastColPaint = redPaint
                        )
                        vetRowIdx++
                    }
                }
                y += 14f
            }

            // Products sales details
            if (data.products.isNotEmpty()) {
                newPageIfNeeded(48f)
                canvas.drawText(data.t.productsLabel, margin, y + 8f, sectionPaint)
                y += 14f
                drawRow(
                    listOf(data.t.date to contentWidth * 0.16f, data.t.farmLabel to contentWidth * 0.20f, data.t.productNameCol to contentWidth * 0.26f, data.t.qty to contentWidth * 0.18f, data.t.amount to contentWidth * 0.20f),
                    fillHeader, headerTextPaint
                )
                var prodRowIdx = 0
                data.products.forEach { r ->
                    r.items.forEach { item ->
                        drawRow(
                            listOf(
                                formatEpochDay(r.dateEpochDay) to contentWidth * 0.16f,
                                (data.fieldNames[r.fieldId] ?: "") to contentWidth * 0.20f,
                                item.productName to contentWidth * 0.26f,
                                "${formatNum(item.quantity)} ${productUnitText(item.unit, data.t)}" to contentWidth * 0.18f,
                                formatNum(item.totalAmount) to contentWidth * 0.20f
                            ),
                            if (prodRowIdx % 2 == 1) fillAlt else null, textPaint
                        )
                        prodRowIdx++
                    }
                }
            }

            // Diary notes (separate section, no monthly split)
            if (data.diaryNotes.isNotEmpty()) {
                y += 14f
                newPageIfNeeded(48f)
                canvas.drawText("${data.t.diarySectionTitle} (${data.year})", margin, y + 8f, sectionPaint)
                y += 14f
                drawRow(
                    listOf(
                        data.t.date to contentWidth * 0.16f,
                        data.t.diaryColTitle to contentWidth * 0.24f,
                        data.t.diaryColNote to contentWidth * 0.60f
                    ),
                    fillHeader, headerTextPaint
                )
                data.diaryNotes.forEachIndexed { idx, n ->
                    val noteTitle = n.title.ifBlank { "${data.t.diaryNoteFallback} ${idx + 1}" }
                    val singleLineNote = n.text.replace("\n", " ").trim()
                    val chunks = if (singleLineNote.isEmpty()) listOf("") else singleLineNote.chunked(62)
                    chunks.forEachIndexed { cIdx, chunk ->
                        drawRow(
                            listOf(
                                (if (cIdx == 0) formatEpochDay(n.dateEpochDay) else "") to contentWidth * 0.16f,
                                (if (cIdx == 0) noteTitle else "") to contentWidth * 0.24f,
                                chunk to contentWidth * 0.60f
                            ),
                            if (idx % 2 == 1) fillAlt else null,
                            textPaint
                        )
                    }
                }
            }

            subPaint.textAlign = Paint.Align.CENTER
            canvas.drawText("ADIL FARM • ${data.year} • ${data.t.pageLabel} $pageNum", pageWidth / 2f, pageHeight - 16f, subPaint)
            pdf.finishPage(page)

                FileOutputStream(file).use { pdf.writeTo(it) }
            } finally {
                pdf.close()
            }

            val mime = "application/pdf"
            val location = saveToDownloads(context, file, mime, data.t)
            SavedReport(fileName = file.name, locationLabel = location, shareFile = file, mimeType = mime)
        }
}
