package app.strata.core.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AccountBalance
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
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Laptop
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Percent
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Sell
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Train
import androidx.compose.material.icons.rounded.Wallet
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

val CATEGORY_ICON_MAP: Map<String, ImageVector> =
    linkedMapOf(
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
        "book-open" to Icons.AutoMirrored.Rounded.MenuBook,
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

val CATEGORY_ICON_KEYS: List<String> = CATEGORY_ICON_MAP.keys.toList()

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

fun inferCategoryIconKey(categoryName: String?): String {
    val lower = categoryName?.trim()?.lowercase().orEmpty()
    if (lower.isNotEmpty()) {
        val inferred = CATEGORY_KEYWORDS.firstOrNull { (keywords, _) -> keywords.any { lower.contains(it) } }?.second
        if (inferred != null) return inferred
    }
    return "tag"
}

fun iconForCategory(iconKey: String?, categoryName: String?): ImageVector {
    val explicit = iconKey?.let { CATEGORY_ICON_MAP[it] }
    if (explicit != null) return explicit
    return CATEGORY_ICON_MAP[inferCategoryIconKey(categoryName)] ?: Icons.Rounded.Sell
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CategoryIconPickerSheet(
    title: String,
    selectedKey: String?,
    fallbackCategoryName: String? = null,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = StrataTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val effectiveSelected =
        selectedKey?.takeIf { it in CATEGORY_ICON_MAP }
            ?: inferCategoryIconKey(fallbackCategoryName)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.bgSurface,
        contentColor = colors.textPrimary
    ) {
        Column(
            modifier =
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                for (key in CATEGORY_ICON_KEYS) {
                    val icon = CATEGORY_ICON_MAP[key] ?: Icons.Rounded.Sell
                    val isSelected = key == effectiveSelected
                    Surface(
                        modifier = Modifier.size(48.dp).clip(CircleShape).clickable { onSelect(key) },
                        shape = CircleShape,
                        color = if (isSelected) colors.accentBrand.copy(alpha = 0.2f) else colors.bgElevated,
                        border =
                        BorderStroke(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) colors.accentBrand else colors.borderSubtle
                        )
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = icon,
                                contentDescription = key,
                                tint = if (isSelected) colors.accentBrand else colors.textSecondary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StrataDatePickerDialog(
    initialDate: LocalDate?,
    confirmLabel: String,
    dismissLabel: String,
    onSelect: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
    clearLabel: String? = null,
    onClear: (() -> Unit)? = null
) {
    val colors = StrataTheme.colors
    val initialMillis = initialDate?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli()
    val state = rememberDatePickerState(initialSelectedDateMillis = initialMillis)

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val millis = state.selectedDateMillis
                    if (millis != null) {
                        val picked = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        onSelect(picked)
                    }
                    onDismiss()
                }
            ) {
                Text(confirmLabel, color = colors.accentBrand)
            }
        },
        dismissButton = {
            if (clearLabel != null && onClear != null) {
                TextButton(
                    onClick = {
                        onClear()
                        onDismiss()
                    }
                ) {
                    Text(clearLabel, color = colors.textMuted)
                }
            } else {
                TextButton(onClick = onDismiss) {
                    Text(dismissLabel, color = colors.textSecondary)
                }
            }
        },
        colors = DatePickerDefaults.colors(containerColor = colors.bgSurface)
    ) {
        DatePicker(
            state = state,
            colors =
            DatePickerDefaults.colors(
                containerColor = colors.bgSurface,
                titleContentColor = colors.textPrimary,
                headlineContentColor = colors.textPrimary,
                weekdayContentColor = colors.textMuted,
                subheadContentColor = colors.textSecondary,
                dayContentColor = colors.textPrimary,
                selectedDayContainerColor = colors.accentBrand,
                selectedDayContentColor = colors.textOnAccent,
                todayContentColor = colors.accentBrand,
                todayDateBorderColor = colors.accentBrand
            )
        )
    }
}

@Composable
fun StrataProgressBar(
    progress: Float,
    color: Color,
    modifier: Modifier = Modifier,
    trackColor: Color = StrataTheme.colors.bgElevated,
    height: Dp = 6.dp
) {
    val clamped = progress.coerceIn(0f, 1f)
    Box(
        modifier =
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(height / 2))
            .background(trackColor)
    ) {
        if (clamped > 0f) {
            Box(
                modifier =
                Modifier
                    .fillMaxWidth(clamped)
                    .height(height)
                    .clip(RoundedCornerShape(height / 2))
                    .background(color)
            )
        }
    }
}

@Composable
fun StrataBadge(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    borderColor: Color = containerColor
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor.copy(alpha = 0.35f))
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}
