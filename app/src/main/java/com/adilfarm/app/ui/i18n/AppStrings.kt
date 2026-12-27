package com.adilfarm.app.ui.i18n

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adilfarm.app.domain.model.FieldSection
import com.adilfarm.app.ui.theme.CardBorder
import com.adilfarm.app.ui.theme.DarkGreen
import com.adilfarm.app.ui.theme.PrimaryText
import com.adilfarm.app.ui.theme.SurfaceWhite

enum class AppLanguage(val code: String, val flag: String, val label: String) {
    RU("ru", "\uD83C\uDDF7\uD83C\uDDFA", "RU"),
    HY("hy", "\uD83C\uDDE6\uD83C\uDDF2", "ՀԱՅ");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code == code } ?: RU
    }
}

object LanguageManager {
    private const val PREFS = "adil_farm_lang"
    private const val KEY = "selected_lang"

    fun getSavedLanguage(context: Context): AppLanguage {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY, null)
        return AppLanguage.fromCode(saved)
    }

    fun saveLanguage(context: Context, language: AppLanguage) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY, language.code)
            .apply()
    }

    fun stringsFor(language: AppLanguage): AppStrings =
        when (language) {
            AppLanguage.RU -> ruStrings
            AppLanguage.HY -> hyStrings
        }

    fun getStrings(context: Context): AppStrings = stringsFor(getSavedLanguage(context))
}

val LocalAppLanguage = compositionLocalOf { AppLanguage.RU }
val LocalAppStrings = compositionLocalOf { ruStrings }
val LocalSetAppLanguage = compositionLocalOf<(AppLanguage) -> Unit> { {} }

val S: AppStrings
    @Composable get() = LocalAppStrings.current

@Composable
fun LanguageToggleRow(
    selected: AppLanguage,
    onSelect: (AppLanguage) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = SurfaceWhite.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, CardBorder)
    ) {
        Row(
            modifier = Modifier.padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppLanguage.entries.forEach { lang ->
                val isActive = lang == selected
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (isActive) DarkGreen else Color.Transparent)
                        .clickable { onSelect(lang) }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${lang.flag} ${lang.label}",
                        fontSize = 12.sp,
                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                        color = if (isActive) Color.White else PrimaryText,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

data class AppStrings(
    // 1. Sections
    val secIrrigation: String,
    val secWork: String,
    val secTreatment: String,
    val secOtherExpenses: String,
    val secHarvest: String,
    val secPlanner: String,
    val secReport: String,

    // 2. Common
    val cancel: String,
    val delete: String,
    val save: String,
    val create: String,
    val add: String,
    val close: String,
    val farmTypeOrchard: String,
    val farmTypeLivestock: String,
    val farmTypeCattle: String,
    val chooseDirectionTitle: String,
    val chooseAnimalTypeTitle: String,
    val newFarmTitle: String,
    val farmNameRequired: String,
    val headCountOptional: String,
    val secAnimals: String,
    val secFeed: String,
    val secVet: String,
    val secBreeding: String,
    val secLivestockSales: String,
    val comingSoonHint: String,
    val farmTypePlot: String,
    val farmTypeFarm: String,
    val filterPlots: String,
    val filterFarms: String,
    val noteOrCountOptional: String,
    val secProducts: String,
    val unitBale: String,
    val unitBag: String,
    val unitPcs: String,
    val unitFrame: String,
    val feedNameRequired: String,
    val newFeedTitle: String,
    val editFeedTitle: String,
    val noFeedYet: String,
    val deleteFeedTitle: String,
    val errEnterFeedName: String,
    val vetItemRequired: String,
    val newVetTitle: String,
    val editVetTitle: String,
    val noVetYet: String,
    val deleteVetTitle: String,
    val errEnterVetItem: String,
    val productNameRequired: String,
    val newProductTitle: String,
    val editProductTitle: String,
    val noProductsYet: String,
    val deleteProductTitle: String,
    val errEnterProductName: String,
    val pricePerUnitRequired: String,
    val priceRequired: String,
    val quantityRequired: String,
    val errEnterPrice: String,
    val qtyLabelShort: String,
    val addAnotherBtn: String,
    val feedExpensesRow: String,
    val vetExpensesRow: String,
    val productsSalesRow: String,
    val edit: String,
    val done: String,
    val share: String,
    val back: String,
    val select: String,
    val selectDate: String,
    val date: String,
    val noteOptional: String,
    val protection: String,
    val fertilizer: String,
    val all: String,
    val unitL: String,
    val unitKg: String,
    val unitHa: String,
    val unitTrees: String,
    val unitHour: String,
    val unitMin: String,
    val languageLabel: String,

    // 3. Home & Plots
    val plot: String,
    val plotDefaultPrefix: String,
    val allPlots: String,
    val plotsList: String,
    val backToPlots: String,
    val tapToChangePlot: String,
    val tapToChangeFarm: String,
    val openSection: String,
    val noPlotsYet: String,
    val tapPlusToCreatePlot: String,
    val newPlot: String,
    val editPlot: String,
    val plotNameRequired: String,
    val enterPlotName: String,
    val areaHaOptional: String,
    val treeCountOptional: String,
    val createPlot: String,
    val deletePlotTitle: String,
    val deletePlotMsgFormat: String,
    val globalReport: String,
    val globalPlanner: String,
    val totalPlotsSuffix: String,

    // 4. Auth, Trial & Account
    val loginTitle: String,
    val trialExpiredTitle: String,
    val signInWithGoogle: String,
    val tryWithoutLogin: String,
    val continueWithoutLogin: String,
    val daysShortSuffix: String,
    val trialModeTitle: String,
    val daysLeftLabel: String,
    val trialInfoDialog: String,
    val loginSubtitle: String,
    val trialExpiredSubtitle: String,
    val accountTitle: String,
    val googleAccountFallback: String,
    val contactDeveloper: String,
    val developerEmailToast: String,
    val cloudConnected: String,
    val cloudWaiting: String,
    val signOut: String,
    val signOutAccount: String,
    val deleteAccountAndData: String,
    val deleteAccountTitle: String,
    val deleteAccountMsg: String,

    // 5. Irrigation
    val totalIrrigation: String,
    val noIrrigationYet: String,
    val durationLabel: String,
    val newIrrigation: String,
    val editIrrigation: String,
    val hoursLabel: String,
    val minutesLabel: String,
    val errEnterDuration: String,
    val errMinutesRange: String,
    val deleteIrrigationTitle: String,
    val deleteRecordMsg: String,

    // 6. Work
    val noWorksYet: String,
    val newWork: String,
    val editWork: String,
    val workTypeRequired: String,
    val workTotalCostRequired: String,
    val errEnterWorkType: String,
    val errEnterTotalCost: String,
    val deleteWorkTitle: String,
    val deleteNamedMsgFormat: String,

    // 7. Treatment & Fertilizer
    val noRecordsYet: String,
    val addProtection: String,
    val addAnotherProduct: String,
    val mixTotalLabel: String,
    val addFertilizer: String,
    val newRecord: String,
    val editRecord: String,
    val productOrFertRequired: String,
    val qtyRequired: String,
    val costLabel: String,
    val costRequired: String,
    val errEnterTreatmentName: String,
    val errEnterQty: String,
    val errEnterCost: String,
    val deleteRecordTitle: String,

    // 8. Other Expenses
    val totalExpensesLabel: String,
    val noOtherExpensesYet: String,
    val newExpense: String,
    val editExpense: String,
    val purchaseNameRequired: String,
    val errEnterPurchaseName: String,
    val deleteExpenseTitle: String,

    // 9. Harvest
    val totalIncomeLabel: String,
    val noHarvestYet: String,
    val newHarvestSale: String,
    val editSale: String,
    val harvestProductRequired: String,
    val saleDateLabel: String,
    val qtyKgRequired: String,
    val pricePerKgRequired: String,
    val totalAmountLabel: String,
    val errEnterHarvestProduct: String,
    val errEnterQtyKg: String,
    val errEnterPricePerKg: String,
    val deleteSaleTitle: String,

    // 10. Planner & Notifications
    val noTasksYet: String,
    val newTask: String,
    val editTask: String,
    val taskTitleRequired: String,
    val selectPlotLabel: String,
    val dueDateLabel: String,
    val statusDone: String,
    val statusNotDone: String,
    val reminderNote: String,
    val errEnterTaskTitle: String,
    val deleteTaskTitle: String,
    val notificationTitle: String,
    val notificationTomorrowPrefix: String,
    val notificationChannelName: String,

    // 11. Report & Export
    val tabFinance: String,
    val tabByPlot: String,
    val tabIrrigationDates: String,
    val totalIncomes: String,
    val harvestSalesRow: String,
    val totalExpenses: String,
    val netResult: String,
    val showRecords: String,
    val noRecordsForPeriod: String,
    val reportTapHint: String,
    val exportReport: String,
    val reportSaved: String,
    val downloadsFolder: String,
    val annualReport: String,
    val monthLabel: String,
    val summaryLabel: String,
    val totalForYear: String,
    val finalResult: String,
    val valueLabel: String,
    val months: List<String>,

    // 12. System messages & errors
    val errMaxPlotsLite: String,
    val errGoogleSignInFailed: String,
    val errCloudLoad: String,
    val errCloudMerge: String,
    val errExportSave: String,
    val errDeleteAccount: String
) {
    fun sectionTitle(section: FieldSection): String = when (section) {
        FieldSection.IRRIGATION -> secIrrigation
        FieldSection.WORK -> secWork
        FieldSection.TREATMENT_FERTILIZER -> secTreatment
        FieldSection.OTHER_EXPENSES -> secOtherExpenses
        FieldSection.HARVEST -> secHarvest
        FieldSection.FEED -> secFeed
        FieldSection.VET -> secVet
        FieldSection.PRODUCTS -> secProducts
        FieldSection.PLANNER -> secPlanner
        FieldSection.REPORT -> secReport
    }
}

val ruStrings = AppStrings(
    secIrrigation = "Полив",
    secWork = "Работы",
    secTreatment = "Защита и удобрения",
    secOtherExpenses = "Прочие расходы",
    secHarvest = "Урожай",
    secPlanner = "Планировщик",
    secReport = "Отчёт",

    cancel = "Отмена",
    delete = "Удалить",
    save = "Сохранить",
    create = "Создать",
    add = "Добавить",
    close = "Закрыть",
    farmTypeOrchard = "Сад",
    farmTypeLivestock = "Животноводство",
    farmTypeCattle = "Скотоводство",
    chooseDirectionTitle = "Выберите направление",
    chooseAnimalTypeTitle = "Выберите вид",
    newFarmTitle = "Новая ферма",
    farmNameRequired = "Название фермы *",
    headCountOptional = "Количество / примечание",
    secAnimals = "Поголовье",
    secFeed = "Корма",
    secVet = "Ветеринария",
    secBreeding = "Осеменение и отёл",
    secLivestockSales = "Продукция",
    comingSoonHint = "Раздел добавляется следующим шагом",
    farmTypePlot = "Участок",
    farmTypeFarm = "Ферма",
    filterPlots = "Участки",
    filterFarms = "Фермы",
    noteOrCountOptional = "Количество / примечание",
    secProducts = "Продукция",
    unitBale = "тюк",
    unitBag = "мешок",
    unitPcs = "шт",
    unitFrame = "рамка",
    feedNameRequired = "Название корма *",
    newFeedTitle = "Добавить корм",
    editFeedTitle = "Изменить запись корма",
    noFeedYet = "Записей о кормах пока нет",
    deleteFeedTitle = "Удалить эту запись?",
    errEnterFeedName = "Введите название корма (например: Сено, Ячмень)",
    vetItemRequired = "Препарат / услуга *",
    newVetTitle = "Добавить запись",
    editVetTitle = "Изменить запись",
    noVetYet = "Записей пока нет",
    deleteVetTitle = "Удалить эту запись?",
    errEnterVetItem = "Введите название препарата или услуги",
    productNameRequired = "Название продукции *",
    newProductTitle = "Добавить продажу",
    editProductTitle = "Изменить продажу",
    noProductsYet = "Записей о продукции пока нет",
    deleteProductTitle = "Удалить эту запись?",
    errEnterProductName = "Введите название (например: Сыр, Молоко, Мясо)",
    pricePerUnitRequired = "Цена за единицу *",
    priceRequired = "Цена *",
    quantityRequired = "Количество *",
    errEnterPrice = "Введите цену",
    qtyLabelShort = "Кол-во",
    addAnotherBtn = "+ Добавить ещё",
    feedExpensesRow = "Корма",
    vetExpensesRow = "Ветеринария",
    productsSalesRow = "Продукция",
    edit = "Редактировать",
    done = "Готово",
    share = "Поделиться",
    back = "Назад",
    select = "Выбрать",
    selectDate = "Выбрать дату",
    date = "Дата",
    noteOptional = "Примечание (необязательно)",
    protection = "Защита",
    fertilizer = "Удобрение",
    all = "Все",
    unitL = "л",
    unitKg = "кг",
    unitHa = "га",
    unitTrees = "дер.",
    unitHour = "ч",
    unitMin = "мин",
    languageLabel = "Язык",

    plot = "Участок",
    plotDefaultPrefix = "Участок",
    allPlots = "Все участки",
    plotsList = "Список участков",
    backToPlots = "Назад к списку участков",
    tapToChangePlot = "Нажмите, чтобы сменить участок",
    tapToChangeFarm = "Нажмите, чтобы сменить ферму",
    openSection = "Открыть раздел",
    noPlotsYet = "Участков пока нет",
    tapPlusToCreatePlot = "Нажмите «+» внизу, чтобы создать участок",
    newPlot = "Новый участок",
    editPlot = "Редактировать участок",
    plotNameRequired = "Название участка *",
    enterPlotName = "Введите название участка",
    areaHaOptional = "Площадь, га (необязательно)",
    treeCountOptional = "Количество деревьев (необязательно)",
    createPlot = "Создать участок",
    deletePlotTitle = "Удалить участок?",
    deletePlotMsgFormat = "Участок «%s» и все его записи будут удалены.",
    globalReport = "Общий отчёт",
    globalPlanner = "Общий планировщик",
    totalPlotsSuffix = "уч.",

    loginTitle = "Вход в аккаунт",
    trialExpiredTitle = "Пробный период завершён",
    signInWithGoogle = "Войти через Google",
    tryWithoutLogin = "Попробовать без входа",
    continueWithoutLogin = "Продолжить без входа",
    daysShortSuffix = "дн.",
    trialModeTitle = "Пробный режим",
    daysLeftLabel = "Осталось дней: ",
    trialInfoDialog = "Сейчас ваши данные сохраняются на телефоне. Войдите через Google, чтобы сохранить всё в облако без потерь.",
    loginSubtitle = "Войдите через Google, чтобы ваши участки, записи и отчёты безопасно хранились в облаке и не терялись при смене телефона.",
    trialExpiredSubtitle = "7 дней пробного режима подошли к концу. Войдите через Google, чтобы сохранить все ваши данные в облако и продолжить работу.",
    accountTitle = "Аккаунт",
    googleAccountFallback = "Google-аккаунт",
    contactDeveloper = "Связаться с разработчиком",
    developerEmailToast = "Почта: ADILFARM@proton.me",
    cloudConnected = "Облако Firebase подключено.",
    cloudWaiting = "Ожидание подключения к облаку.",
    signOut = "Выйти",
    signOutAccount = "Выйти из аккаунта",
    deleteAccountAndData = "Удалить аккаунт и данные",
    deleteAccountTitle = "Удалить аккаунт?",
    deleteAccountMsg = "Ваш аккаунт и все данные в облаке будут удалены без возможности восстановления.",

    totalIrrigation = "Всего полива:",
    noIrrigationYet = "Записей полива пока нет",
    durationLabel = "Длительность:",
    newIrrigation = "Новый полив",
    editIrrigation = "Редактировать полив",
    hoursLabel = "Часы",
    minutesLabel = "Минуты",
    errEnterDuration = "Укажите продолжительность полива",
    errMinutesRange = "Минуты должны быть от 0 до 59",
    deleteIrrigationTitle = "Удалить запись полива?",
    deleteRecordMsg = "Эта запись будет удалена.",

    noWorksYet = "Записей работ пока нет",
    newWork = "Новая работа",
    editWork = "Редактировать работу",
    workTypeRequired = "Вид работы *",
    workTotalCostRequired = "Общая стоимость всей работы *",
    errEnterWorkType = "Введите вид работы",
    errEnterTotalCost = "Введите общую стоимость",
    deleteWorkTitle = "Удалить работу?",
    deleteNamedMsgFormat = "Запись «%s» будет удалена.",

    noRecordsYet = "Записей пока нет",
    addProtection = "Добавить защиту",
    addAnotherProduct = "Добавить ещё",
    mixTotalLabel = "Итого за смесь:",
    addFertilizer = "Добавить удобрение",
    newRecord = "Новая запись",
    editRecord = "Редактировать запись",
    productOrFertRequired = "Название препарата / удобрения *",
    qtyRequired = "Кол-во *",
    costLabel = "Стоимость:",
    costRequired = "Стоимость *",
    errEnterTreatmentName = "Введите название",
    errEnterQty = "Введите количество",
    errEnterCost = "Введите стоимость",
    deleteRecordTitle = "Удалить запись?",

    totalExpensesLabel = "Итого расходы:",
    noOtherExpensesYet = "Записей прочих расходов пока нет",
    newExpense = "Новый расход",
    editExpense = "Редактировать расход",
    purchaseNameRequired = "Название покупки *",
    errEnterPurchaseName = "Введите название покупки",
    deleteExpenseTitle = "Удалить расход?",

    totalIncomeLabel = "Итого доход:",
    noHarvestYet = "Продаж урожая пока нет",
    newHarvestSale = "Новая продажа урожая",
    editSale = "Редактировать продажу",
    harvestProductRequired = "Название продукта *",
    saleDateLabel = "Дата продажи",
    qtyKgRequired = "Кол-во, кг *",
    pricePerKgRequired = "Цена за 1 кг *",
    totalAmountLabel = "Общая сумма:",
    errEnterHarvestProduct = "Введите название продукта",
    errEnterQtyKg = "Введите количество в кг",
    errEnterPricePerKg = "Введите цену за 1 кг",
    deleteSaleTitle = "Удалить продажу?",

    noTasksYet = "Запланированных задач пока нет",
    newTask = "Новая задача",
    editTask = "Редактировать задачу",
    taskTitleRequired = "Название задачи *",
    selectPlotLabel = "Выберите участок",
    dueDateLabel = "Дата выполнения",
    statusDone = "Выполнено",
    statusNotDone = "Не выполнено",
    reminderNote = "Напоминание придёт за 1 день до срока в 09:00.",
    errEnterTaskTitle = "Введите название задачи",
    deleteTaskTitle = "Удалить задачу?",
    notificationTitle = "Напоминание ADIL FARM",
    notificationTomorrowPrefix = "Завтра:",
    notificationChannelName = "Напоминания планировщика",

    tabFinance = "Финансы",
    tabByPlot = "По участкам",
    tabIrrigationDates = "Даты полива",
    totalIncomes = "Итого доходы",
    harvestSalesRow = "Продажа урожая",
    totalExpenses = "Итого расходы",
    netResult = "Чистый результат",
    showRecords = "Показать записи",
    noRecordsForPeriod = "За выбранный период записей пока нет.",
    reportTapHint = "Нажмите на любой пункт выше, чтобы открыть список записей. Полив и планировщик не включаются в расходы.",
    exportReport = "Экспорт отчёта",
    reportSaved = "Отчёт сохранён",
    downloadsFolder = "Загрузки",
    annualReport = "Годовой отчёт",
    monthLabel = "Месяц",
    summaryLabel = "Сводка",
    totalForYear = "Итого за год",
    finalResult = "Итоговый результат",
    valueLabel = "Значение",
    months = listOf(
        "Январь", "Февраль", "Март", "Апрель", "Май", "Июнь",
        "Июль", "Август", "Сентябрь", "Октябрь", "Ноябрь", "Декабрь"
    ),

    errMaxPlotsLite = "В версии Lite можно создать максимум 10 участков.",
    errGoogleSignInFailed = "Не удалось войти через Google.",
    errCloudLoad = "Ошибка загрузки из облака",
    errCloudMerge = "Ошибка объединения данных с облаком",
    errExportSave = "Ошибка сохранения Excel / PDF",
    errDeleteAccount = "Не удалось удалить аккаунт (возможно, нужно выйти и войти снова)"
)

val hyStrings = AppStrings(
    secIrrigation = "Ոռոգում",
    secWork = "Աշխատանքներ",
    secTreatment = "Բուժում և պարարտացում",
    secOtherExpenses = "Այլ ծախսեր",
    secHarvest = "Արտադրանք",
    secPlanner = "Առաջադրանք",
    secReport = "Հաշվետվություն",

    cancel = "Չեղարկել",
    delete = "Ջնջել",
    save = "Պահպանել",
    create = "Ստեղծել",
    add = "Ավելացնել",
    close = "Փակել",
    farmTypeOrchard = "Այգի",
    farmTypeLivestock = "Անասնապահություն",
    farmTypeCattle = "Խոշոր անասնապահություն",
    chooseDirectionTitle = "Ընտրեք ուղղությունը",
    chooseAnimalTypeTitle = "Ընտրեք տեսակը",
    newFarmTitle = "Նոր ֆերմա",
    farmNameRequired = "Ֆերմայի անվանումը *",
    headCountOptional = "Քանակ / նշում",
    secAnimals = "Գլխաքանակ",
    secFeed = "Կերեր",
    secVet = "Բուժում և կանխարգելում",
    secBreeding = "Սերմնավորում և ծննդաբերություն",
    secLivestockSales = "Արտադրանք",
    comingSoonHint = "Բաժինը կավելացվի հաջորդ քայլում",
    farmTypePlot = "Հողամաս",
    farmTypeFarm = "Ֆերմա",
    filterPlots = "Հողամասեր",
    filterFarms = "Ֆերմաներ",
    noteOrCountOptional = "Քանակ / նշում",
    secProducts = "Արտադրանք",
    unitBale = "հակ",
    unitBag = "պարկ",
    unitPcs = "հատ",
    unitFrame = "շրջանակ",
    feedNameRequired = "Կերի անվանումը *",
    newFeedTitle = "Ավելացնել կեր",
    editFeedTitle = "Փոխել գրառումը",
    noFeedYet = "Կերերի գրառումներ դեռ չկան",
    deleteFeedTitle = "Ջնջե՞լ այս գրառումը։",
    errEnterFeedName = "Գրեք կերի անվանումը",
    vetItemRequired = "Դեղեր և ծառայություն *",
    newVetTitle = "Ավելացնել գրառում",
    editVetTitle = "Փոխել գրառումը",
    noVetYet = "Գրառումներ դեռ չկան",
    deleteVetTitle = "Ջնջե՞լ այս գրառումը։",
    errEnterVetItem = "Գրեք դեղի կամ ծառայության անունը",
    productNameRequired = "Արտադրանքի անվանումը *",
    newProductTitle = "Ավելացնել վաճառք",
    editProductTitle = "Փոխել վաճառքը",
    noProductsYet = "Արտադրանքի գրառումներ դեռ չկան",
    deleteProductTitle = "Ջնջե՞լ այս գրառումը։",
    errEnterProductName = "Գրեք արտադրանքի անվանումը",
    pricePerUnitRequired = "Միավորի գինը *",
    priceRequired = "Գինը *",
    quantityRequired = "Քանակ *",
    errEnterPrice = "Գրեք գինը",
    qtyLabelShort = "Քանակ",
    addAnotherBtn = "+ Ավելացնել ևս",
    feedExpensesRow = "Կերեր",
    vetExpensesRow = "Բուժում և կանխարգելում",
    productsSalesRow = "Արտադրանք",
    edit = "Խմբագրել",
    done = "Պատրաստ է",
    share = "Կիսվել",
    back = "Հետ",
    select = "Ընտրել",
    selectDate = "Ընտրել օրը",
    date = "Ամսաթիվ",
    noteOptional = "Նշում (ըստ ցանկության)",
    protection = "Բուժում",
    fertilizer = "Պարարտացում",
    all = "Բոլորը",
    unitL = "լ",
    unitKg = "կգ",
    unitHa = "հա",
    unitTrees = "ծառ",
    unitHour = "ժ",
    unitMin = "ր",
    languageLabel = "Լեզու",

    plot = "Հողամաս",
    plotDefaultPrefix = "Հողամաս",
    allPlots = "Բոլոր հողամասերը",
    plotsList = "Հողամասեր",
    backToPlots = "Դեպի հողամասեր",
    tapToChangePlot = "Սեղմեք՝ այլ հողամաս ընտրելու համար",
    tapToChangeFarm = "Սեղմեք՝ այլ ֆերմա ընտրելու համար",
    openSection = "Բացել",
    noPlotsYet = "Դեռ հողամաս չկա",
    tapPlusToCreatePlot = "Սեղմեք ներքևի «+» կոճակը՝ հողամաս ավելացնելու համար",
    newPlot = "Նոր հողամաս",
    editPlot = "Փոխել հողամասի տվյալները",
    plotNameRequired = "Հողամասի անունը *",
    enterPlotName = "Գրեք հողամասի անունը",
    areaHaOptional = "Մակերեսը՝ հա (ըստ ցանկության)",
    treeCountOptional = "Ծառերի քանակը (ըստ ցանկության)",
    createPlot = "Ավելացնել հողամաս",
    deletePlotTitle = "Ջնջե՞լ այս հողամասը։",
    deletePlotMsgFormat = "«%s» հողամասը և դրա բոլոր գրառումները կջնջվեն։",
    globalReport = "Ընդհանուր հաշվետվություն",
    globalPlanner = "Բոլոր առաջադրանքները",
    totalPlotsSuffix = "հող.",

    loginTitle = "Մուտք",
    trialExpiredTitle = "Փորձնական օրերն ավարտվել են",
    signInWithGoogle = "Մուտք գործել Google-ով",
    tryWithoutLogin = "Փորձել առանց գրանցման",
    continueWithoutLogin = "Շարունակել առանց գրանցման",
    daysShortSuffix = "օր",
    trialModeTitle = "Փորձնական օգտագործում",
    daysLeftLabel = "Մնացել է․ ",
    trialInfoDialog = "Առայժմ տվյալները պահվում են հեռախոսում։ Մուտք գործեք Google-ով, որ ամեն ինչ ապահով պահվի ու չկորի։",
    loginSubtitle = "Մուտք գործեք Google-ով, որ ձեր հողամասերն ու գրառումները չկորեն անգամ հեռախոսը փոխելիս։",
    trialExpiredSubtitle = "7 փորձնական օրերն ավարտվեցին։ Մուտք գործեք Google-ով, որ ձեր բոլոր տվյալները պահվեն և շարունակեք աշխատել։",
    accountTitle = "Իմ օգտահաշիվը",
    googleAccountFallback = "Google օգտահաշիվ",
    contactDeveloper = "Հետադարձ կապ",
    developerEmailToast = "Էլ․ փոստ․ ADILFARM@proton.me",
    cloudConnected = "Օնլայն պահուստավորումը միացված է։",
    cloudWaiting = "Սպասում է ինտերնետին՝ պահպանելու համար։",
    signOut = "Դուրս գալ",
    signOutAccount = "Դուրս գալ օգտահաշվից",
    deleteAccountAndData = "Ջնջել օգտահաշիվն ու տվյալները",
    deleteAccountTitle = "Ջնջե՞լ օգտահաշիվը։",
    deleteAccountMsg = "Ձեր օգտահաշիվը և բոլոր պահպանված տվյալները վերջնականապես կջնջվեն։",

    totalIrrigation = "Ընդհանուր ոռոգում․",
    noIrrigationYet = "Դեռ ոռոգման գրառում չկա",
    durationLabel = "Տևել է․",
    newIrrigation = "Ավելացնել ոռոգում",
    editIrrigation = "Փոխել ոռոգումը",
    hoursLabel = "Ժամ",
    minutesLabel = "Րոպե",
    errEnterDuration = "Գրեք, թե ինչքան է տևել ոռոգումը",
    errMinutesRange = "Րոպեները՝ 0-ից 59",
    deleteIrrigationTitle = "Ջնջե՞լ ոռոգման գրառումը։",
    deleteRecordMsg = "Այս գրառումը կջնջվի։",

    noWorksYet = "Դեռ աշխատանքի գրառում չկա",
    newWork = "Ավելացնել աշխատանք",
    editWork = "Փոխել աշխատանքը",
    workTypeRequired = "Ի՞նչ աշխատանք է *",
    workTotalCostRequired = "Ընդհանուր արժեքը *",
    errEnterWorkType = "Գրեք աշխատանքը (օրինակ՝ էտում, փորում)",
    errEnterTotalCost = "Գրեք ընդհանուր գումարը",
    deleteWorkTitle = "Ջնջե՞լ այս աշխատանքը։",
    deleteNamedMsgFormat = "«%s» գրառումը կջնջվի։",

    noRecordsYet = "Դեռ գրառում չկա",
    addProtection = "Ավելացնել բուժում",
    addAnotherProduct = "Ավելացնել ևս մեկը",
    mixTotalLabel = "Ընդհանուր արժեքը.",
    addFertilizer = "Ավելացնել պարարտանյութ",
    newRecord = "Նոր գրառում",
    editRecord = "Փոխել գրառումը",
    productOrFertRequired = "Բուժանյութի / պարարտանյութի անունը *",
    qtyRequired = "Քանակը *",
    costLabel = "Գումարը․",
    costRequired = "Գումարը *",
    errEnterTreatmentName = "Գրեք բուժանյութի անունը",
    errEnterQty = "Գրեք քանակը",
    errEnterCost = "Գրեք գումարը",
    deleteRecordTitle = "Ջնջե՞լ այս գրառումը։",

    totalExpensesLabel = "Ընդհանուր ծախս․",
    noOtherExpensesYet = "Դեռ այլ ծախս չկա",
    newExpense = "Ավելացնել ծախս",
    editExpense = "Փոխել ծախսը",
    purchaseNameRequired = "Ի՞նչ եք գնել / ծախսի անունը *",
    errEnterPurchaseName = "Գրեք, թե ինչի համար է ծախսը",
    deleteExpenseTitle = "Ջնջե՞լ այս ծախսը։",

    totalIncomeLabel = "Ընդհանուր եկամուտ․",
    noHarvestYet = "Դեռ արտադրանք չի վաճառվել",
    newHarvestSale = "Ավելացնել վաճառք",
    editSale = "Փոխել վաճառքը",
    harvestProductRequired = "Արտադրանքի տեսակը *",
    saleDateLabel = "Վաճառքի օրը",
    qtyKgRequired = "Քաշը, կգ *",
    pricePerKgRequired = "1 կգ-ի գինը *",
    totalAmountLabel = "Ընդհանուր գումարը․",
    errEnterHarvestProduct = "Գրեք արտադրանքը (օրինակ՝ ծիրան, դեղձ, խաղող)",
    errEnterQtyKg = "Գրեք քաշը՝ կիլոգրամով",
    errEnterPricePerKg = "Գրեք 1 կգ-ի գինը",
    deleteSaleTitle = "Ջնջե՞լ այս վաճառքը։",

    noTasksYet = "Դեռ առաջադրանքներ չկա",
    newTask = "Նոր առաջադրանք",
    editTask = "Փոխել առաջադրանքը",
    taskTitleRequired = "Ի՞նչ պետք է անել *",
    selectPlotLabel = "Ընտրեք հողամասը",
    dueDateLabel = "Ո՞ր օրվա համար",
    statusDone = "Կատարված է",
    statusNotDone = "Դեռ չի կատարվել",
    reminderNote = "Հիշեցումը կգա 1 օր առաջ՝ առավոտյան 09:00-ին։",
    errEnterTaskTitle = "Գրեք առաջադրանքը (օրինակ՝ սրսկել այգին)",
    deleteTaskTitle = "Ջնջե՞լ այս առաջադրանքը։",
    notificationTitle = "ADIL FARM․ Հիշեցում",
    notificationTomorrowPrefix = "Վաղը․",
    notificationChannelName = "Առաջադրանքների հիշեցումներ",

    tabFinance = "Ֆինանսներ",
    tabByPlot = "Ըստ հողամասերի",
    tabIrrigationDates = "Ոռոգման օրերը",
    totalIncomes = "Ընդհանուր եկամուտ",
    harvestSalesRow = "Արտադրանքի վաճառք",
    totalExpenses = "Ընդհանուր ծախս",
    netResult = "Զուտ եկամուտ",
    showRecords = "Տեսնել ցանկը",
    noRecordsForPeriod = "Այս ընթացքում գրառում չկա։",
    reportTapHint = "Սեղմեք վերևի ցանկացած տողի վրա՝ մանրամասները տեսնելու համար։ Ոռոգումն ու առաջադրանքները ծախսերի մեջ չեն հաշվվում։",
    exportReport = "Պահպանել / ուղարկել հաշվետվությունը",
    reportSaved = "Պահպանված է",
    downloadsFolder = "Ներբեռնումներ (Downloads)",
    annualReport = "Տարեկան հաշվետվություն",
    monthLabel = "Ամիս",
    summaryLabel = "Ամփոփում",
    totalForYear = "Ամբողջ տարվա ընդհանուր",
    finalResult = "Վերջնական արդյունք",
    valueLabel = "Գումար / Քանակ",
    months = listOf(
        "Հունվար", "Փետրվար", "Մարտ", "Ապրիլ", "Մայիս", "Հունիս",
        "Հուլիս", "Օգոստոս", "Սեպտեմբեր", "Հոկտեմբեր", "Նոյեմբեր", "Դեկտեմբեր"
    ),

    errMaxPlotsLite = "Lite տարբերակում կարելի է ունենալ մինչև 10 հողամաս։",
    errGoogleSignInFailed = "Չստացվեց մուտք գործել Google-ով։",
    errCloudLoad = "Չստացվեց բացել տվյալները",
    errCloudMerge = "Չստացվեց միացնել հեռախոսի ու պահպանված տվյալները",
    errExportSave = "Չստացվեց պահպանել Excel / PDF ֆայլը",
    errDeleteAccount = "Չստացվեց ջնջել օգտահաշիվը (փորձեք դուրս գալ ու նորից մուտք գործել)"
)
