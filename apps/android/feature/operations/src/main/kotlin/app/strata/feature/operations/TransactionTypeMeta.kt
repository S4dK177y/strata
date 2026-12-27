package app.strata.feature.operations

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.ElectricBolt
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Laptop
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Percent
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Sell
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Train
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material.icons.rounded.Wallet
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.Work
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import app.strata.core.designsystem.StrataColors
import app.strata.core.finance.TransactionType

enum class CategoryFilterMode { EXPENSE, INCOME_ACTIVE, INCOME_PASSIVE, NONE }

enum class AccountDirection { OUT, IN, TRANSFER }

data class TransactionTypeUiMeta(
    val type: TransactionType,
    val isPrimary: Boolean,
    @param:StringRes val labelRes: Int,
    val sign: String,
    val accountDirection: AccountDirection,
    val categoryFilter: CategoryFilterMode
)

val PRIMARY_TYPES: List<TransactionType> =
    listOf(
        TransactionType.EXPENSE,
        TransactionType.INCOME,
        TransactionType.TRANSFER
    )

val EXTENDED_TYPES: List<TransactionType> =
    listOf(
        TransactionType.COMPENSATION,
        TransactionType.PASSIVE_INCOME,
        TransactionType.TRANSIT_IN,
        TransactionType.TRANSIT_OUT,
        TransactionType.DEBT_GIVEN,
        TransactionType.DEBT_RECEIVED_BACK,
        TransactionType.DEBT_BORROWED,
        TransactionType.DEBT_PAID_BACK
    )

val ALL_TYPES: List<TransactionType> = PRIMARY_TYPES + EXTENDED_TYPES

fun transactionTypeMeta(type: TransactionType): TransactionTypeUiMeta = when (type) {
    TransactionType.EXPENSE -> TransactionTypeUiMeta(
        type = type,
        isPrimary = true,
        labelRes = R.string.tx_type_expense,
        sign = "−",
        accountDirection = AccountDirection.OUT,
        categoryFilter = CategoryFilterMode.EXPENSE
    )
    TransactionType.INCOME -> TransactionTypeUiMeta(
        type = type,
        isPrimary = true,
        labelRes = R.string.tx_type_income,
        sign = "+",
        accountDirection = AccountDirection.IN,
        categoryFilter = CategoryFilterMode.INCOME_ACTIVE
    )
    TransactionType.TRANSFER -> TransactionTypeUiMeta(
        type = type,
        isPrimary = true,
        labelRes = R.string.tx_type_transfer,
        sign = "",
        accountDirection = AccountDirection.TRANSFER,
        categoryFilter = CategoryFilterMode.NONE
    )
    TransactionType.COMPENSATION -> TransactionTypeUiMeta(
        type = type,
        isPrimary = false,
        labelRes = R.string.tx_type_compensation,
        sign = "+",
        accountDirection = AccountDirection.IN,
        categoryFilter = CategoryFilterMode.EXPENSE
    )
    TransactionType.PASSIVE_INCOME -> TransactionTypeUiMeta(
        type = type,
        isPrimary = false,
        labelRes = R.string.tx_type_passive_income,
        sign = "+",
        accountDirection = AccountDirection.IN,
        categoryFilter = CategoryFilterMode.INCOME_PASSIVE
    )
    TransactionType.TRANSIT_IN -> TransactionTypeUiMeta(
        type = type,
        isPrimary = false,
        labelRes = R.string.tx_type_transit_in,
        sign = "+",
        accountDirection = AccountDirection.IN,
        categoryFilter = CategoryFilterMode.NONE
    )
    TransactionType.TRANSIT_OUT -> TransactionTypeUiMeta(
        type = type,
        isPrimary = false,
        labelRes = R.string.tx_type_transit_out,
        sign = "−",
        accountDirection = AccountDirection.OUT,
        categoryFilter = CategoryFilterMode.NONE
    )
    TransactionType.DEBT_GIVEN -> TransactionTypeUiMeta(
        type = type,
        isPrimary = false,
        labelRes = R.string.tx_type_debt_given,
        sign = "−",
        accountDirection = AccountDirection.OUT,
        categoryFilter = CategoryFilterMode.NONE
    )
    TransactionType.DEBT_RECEIVED_BACK -> TransactionTypeUiMeta(
        type = type,
        isPrimary = false,
        labelRes = R.string.tx_type_debt_received_back,
        sign = "+",
        accountDirection = AccountDirection.IN,
        categoryFilter = CategoryFilterMode.NONE
    )
    TransactionType.DEBT_BORROWED -> TransactionTypeUiMeta(
        type = type,
        isPrimary = false,
        labelRes = R.string.tx_type_debt_borrowed,
        sign = "+",
        accountDirection = AccountDirection.IN,
        categoryFilter = CategoryFilterMode.NONE
    )
    TransactionType.DEBT_PAID_BACK -> TransactionTypeUiMeta(
        type = type,
        isPrimary = false,
        labelRes = R.string.tx_type_debt_paid_back,
        sign = "−",
        accountDirection = AccountDirection.OUT,
        categoryFilter = CategoryFilterMode.NONE
    )
}

fun colorForTransactionType(type: TransactionType, colors: StrataColors): Color = when (type) {
    TransactionType.EXPENSE -> colors.moneyExpense
    TransactionType.INCOME,
    TransactionType.PASSIVE_INCOME -> colors.moneyIncome
    TransactionType.COMPENSATION -> colors.moneyCompensation
    TransactionType.TRANSFER -> colors.textPrimary
    TransactionType.TRANSIT_IN,
    TransactionType.TRANSIT_OUT -> colors.textSecondary
    TransactionType.DEBT_GIVEN,
    TransactionType.DEBT_RECEIVED_BACK -> colors.debtLent
    TransactionType.DEBT_BORROWED,
    TransactionType.DEBT_PAID_BACK -> colors.debtBorrowed
}

fun iconForTransactionType(type: TransactionType): ImageVector = when (type) {
    TransactionType.EXPENSE -> Icons.Rounded.TrendingDown
    TransactionType.INCOME -> Icons.Rounded.TrendingUp
    TransactionType.TRANSFER -> Icons.Rounded.SwapHoriz
    TransactionType.COMPENSATION -> Icons.Rounded.Replay
    TransactionType.PASSIVE_INCOME -> Icons.Rounded.Percent
    TransactionType.TRANSIT_IN,
    TransactionType.DEBT_BORROWED -> Icons.Rounded.ArrowDownward
    TransactionType.TRANSIT_OUT,
    TransactionType.DEBT_PAID_BACK -> Icons.Rounded.ArrowUpward
    TransactionType.DEBT_GIVEN -> Icons.Rounded.Handshake
    TransactionType.DEBT_RECEIVED_BACK -> Icons.Rounded.Undo
}

private val CATEGORY_ICON_MAP: Map<String, ImageVector> =
    mapOf(
        "shopping-cart" to Icons.Rounded.ShoppingCart,
        "utensils" to Icons.Rounded.Restaurant,
        "coffee" to Icons.Rounded.Coffee,
        "car" to Icons.Rounded.DirectionsCar,
        "bus" to Icons.Rounded.DirectionsBus,
        "train-front" to Icons.Rounded.Train,
        "fuel" to Icons.Rounded.LocalGasStation,
        "home" to Icons.Rounded.Home,
        "building-2" to Icons.Rounded.Home,
        "zap" to Icons.Rounded.ElectricBolt,
        "wifi" to Icons.Rounded.Wifi,
        "smartphone" to Icons.Rounded.Smartphone,
        "heart-pulse" to Icons.Rounded.MonitorHeart,
        "stethoscope" to Icons.Rounded.MedicalServices,
        "heart" to Icons.Rounded.Favorite,
        "shopping-bag" to Icons.Rounded.ShoppingBag,
        "scissors" to Icons.Rounded.ContentCut,
        "plane" to Icons.Rounded.Flight,
        "briefcase" to Icons.Rounded.Work,
        "laptop" to Icons.Rounded.Laptop,
        "percent" to Icons.Rounded.Percent,
        "landmark" to Icons.Rounded.AccountBalance,
        "shield" to Icons.Rounded.Shield,
        "gift" to Icons.Rounded.CardGiftcard,
        "graduation-cap" to Icons.Rounded.School,
        "book-open" to Icons.Rounded.MenuBook,
        "baby" to Icons.Rounded.ChildCare,
        "gamepad-2" to Icons.Rounded.SportsEsports,
        "dumbbell" to Icons.Rounded.FitnessCenter,
        "paw-print" to Icons.Rounded.Pets,
        "wrench" to Icons.Rounded.Build,
        "music" to Icons.Rounded.MusicNote,
        "film" to Icons.Rounded.Movie,
        "wallet" to Icons.Rounded.Wallet,
        "coins" to Icons.Rounded.MonetizationOn,
        "tag" to Icons.Rounded.Sell
    )

private val CATEGORY_KEYWORDS: List<Pair<List<String>, String>> =
    listOf(
        listOf("продукт", "супермарк", "магазин", "еда", "grocer", "supermarket") to "shopping-cart",
        listOf("кафе", "ресторан", "обед", "ужин", "dining", "restaurant", "food") to "utensils",
        listOf("кофе", "кофейн", "чай", "coffee") to "coffee",
        listOf("топлив", "бензин", "азс", "заправ", "fuel", "gas") to "fuel",
        listOf("автобус", "метро", "обществен", "bus", "transit") to "bus",
        listOf("поезд", "электрич", "ржд", "train") to "train-front",
        listOf("транспорт", "такси", "авто", "машин", "парков", "transport", "taxi", "car") to "car",
        listOf("интернет", "wifi", "wi-fi", "роутер", "internet") to "wifi",
        listOf("электр", "свет", "энерг", "electric", "utility") to "zap",
        listOf("жиль", "жку", "аренд", "коммунал", "кварт", "дом", "housing", "rent", "home") to "home",
        listOf("подпис", "связ", "телефон", "мобиль", "сотов", "subscrip", "mobile", "phone") to "smartphone",
        listOf("здоров", "аптек", "лекар", "клиник", "медиц", "health", "pharmacy") to "heart-pulse",
        listOf("врач", "стоматолог", "анализ", "doctor", "dentist") to "stethoscope",
        listOf("красот", "стриж", "салон", "барбер", "уход", "beauty", "salon") to "scissors",
        listOf("покуп", "одежд", "обув", "маркет", "озон", "вайлдбер", "shopping", "cloth") to "shopping-bag",
        listOf("путешест", "отпуск", "билет", "отель", "перелет", "авиа", "travel", "flight") to "plane",
        listOf("зарплат", "оклад", "аванс", "работ", "salary", "payroll") to "briefcase",
        listOf("подработ", "фриланс", "проект", "софт", "freelance", "software") to "laptop",
        listOf("кэшбэк", "кешбэк", "cashback", "бонус") to "percent",
        listOf("процент", "вклад", "дивиденд", "инвест", "накоп", "interest", "dividend") to "landmark",
        listOf("страхов", "налог", "штраф", "insurance", "tax") to "shield",
        listOf("подар", "цвет", "праздник", "gift") to "gift",
        listOf("спорт", "фитнес", "зал", "трениров", "sport", "gym", "fitness") to "dumbbell",
        listOf("учеб", "образован", "курс", "универ", "education", "course") to "graduation-cap",
        listOf("книг", "book") to "book-open",
        listOf("дет", "ребен", "ребён", "садик", "baby", "kids") to "baby",
        listOf("игр", "steam", "развлеч", "game", "entertainment") to "gamepad-2",
        listOf("животн", "питом", "кот", "собак", "корм", "pet", "vet") to "paw-print",
        listOf("ремонт", "инструм", "строит", "repair", "tools") to "wrench",
        listOf("музык", "музыка", "music") to "music",
        listOf("кино", "театр", "фильм", "movie", "cinema") to "film"
    )

fun iconForCategory(iconKey: String?, categoryName: String?): ImageVector {
    val explicit = iconKey?.let { CATEGORY_ICON_MAP[it] }
    if (explicit != null) return explicit

    val lower = categoryName?.trim()?.lowercase().orEmpty()
    if (lower.isNotEmpty()) {
        val inferred = CATEGORY_KEYWORDS.firstOrNull { (keywords, _) -> keywords.any { lower.contains(it) } }?.second
        val vector = inferred?.let { CATEGORY_ICON_MAP[it] }
        if (vector != null) return vector
    }
    return Icons.Rounded.Sell
}
