package app.strata.feature.pushcapture

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.strata.core.designsystem.FrostedGlassCard
import app.strata.core.designsystem.StrataBadge
import app.strata.core.designsystem.StrataPrimaryButton
import app.strata.core.designsystem.StrataSecondaryButton
import app.strata.core.designsystem.StrataSegmentedPill
import app.strata.core.designsystem.StrataTextField
import app.strata.core.designsystem.StrataTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PushCaptureScreen(onBack: () -> Unit, viewModel: PushCaptureViewModel = hiltViewModel()) {
    val colors = StrataTheme.colors
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val listenerGranted by viewModel.listenerGranted.collectAsStateWithLifecycle()
    val entries by viewModel.inspectorEntries.collectAsStateWithLifecycle()
    val testerFeedback by viewModel.testerFeedback.collectAsStateWithLifecycle()
    var showRuleEditor by remember { mutableStateOf(false) }
    var editingRule by remember { mutableStateOf<CustomPushRule?>(null) }
    var showMerchantRuleEditor by remember { mutableStateOf(false) }
    var editingMerchantRule by remember { mutableStateOf<MerchantCategoryRule?>(null) }

    DisposableEffect(lifecycleOwner) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    viewModel.refreshListenerStatus()
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.push_back),
                    tint = colors.textPrimary
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.push_screen_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
                Text(
                    text = stringResource(R.string.push_screen_subtitle),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().navigationBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "status") {
                PermissionAndGuideCard(
                    granted = listenerGranted,
                    onOpenAppInfo = {
                        val intent =
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.fromParts("package", context.packageName, null)
                            }
                        runCatching { context.startActivity(intent) }
                    },
                    onOpenListenerSettings = {
                        runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                    }
                )
            }

            item(key = "controls") {
                ControlsAndBanksCard(
                    settings = settings,
                    onAutoCaptureChange = viewModel::setAutoCaptureEnabled,
                    onNotifyChange = viewModel::setNotifyOnDraft,
                    onRemoveCustomPackage = viewModel::removeCustomPackage
                )
            }

            item(key = "tester") {
                ParserTesterCard(
                    feedback = testerFeedback,
                    onRunPreview = { bank, title, text -> viewModel.runTester(bank, title, text, createDraft = false) },
                    onCreateDraft = { bank, title, text -> viewModel.runTester(bank, title, text, createDraft = true) }
                )
            }

            item(key = "custom_rules") {
                CustomRulesCard(
                    rules = settings.customRules,
                    onAddClick = {
                        editingRule = null
                        showRuleEditor = true
                    },
                    onEditClick = { rule ->
                        editingRule = rule
                        showRuleEditor = true
                    },
                    onToggle = viewModel::toggleCustomRule,
                    onDelete = viewModel::deleteCustomRule
                )
            }

            item(key = "merchant_rules") {
                MerchantRulesCard(
                    rules = settings.merchantRules,
                    categories = categories,
                    onAddClick = {
                        editingMerchantRule = null
                        showMerchantRuleEditor = true
                    },
                    onEditClick = { rule ->
                        editingMerchantRule = rule
                        showMerchantRuleEditor = true
                    },
                    onToggle = viewModel::toggleMerchantRule,
                    onDelete = viewModel::deleteMerchantRule
                )
            }

            item(key = "inspector_header") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.push_inspector_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                        Text(
                            text =
                            pluralStringResource(
                                R.plurals.push_inspector_count,
                                entries.size,
                                entries.size,
                                PushInspectorBuffer.MAX_ENTRIES
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted
                        )
                    }
                    if (entries.isNotEmpty()) {
                        TextButton(onClick = viewModel::clearInspector) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                null,
                                tint = colors.moneyExpense,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = " ${stringResource(R.string.push_inspector_clear)}",
                                color = colors.moneyExpense
                            )
                        }
                    }
                }
            }

            if (entries.isEmpty()) {
                item(key = "inspector_empty") {
                    FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(R.string.push_inspector_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted
                        )
                    }
                }
            } else {
                items(entries, key = { it.id }) { entry ->
                    InspectorEntryCard(
                        entry = entry,
                        isCustomPackage = settings.customPackages.any { it.equals(entry.packageName, true) },
                        onAddPackage = { viewModel.addCustomPackage(entry.packageName) }
                    )
                }
            }
        }
    }

    if (showRuleEditor) {
        CustomRuleEditorSheet(
            initialRule = editingRule,
            onDismiss = {
                showRuleEditor = false
                editingRule = null
            },
            onSave = { rule ->
                viewModel.saveCustomRule(rule)
                showRuleEditor = false
                editingRule = null
            }
        )
    }

    if (showMerchantRuleEditor) {
        MerchantRuleEditorSheet(
            initialRule = editingMerchantRule,
            categories = categories,
            onDismiss = {
                showMerchantRuleEditor = false
                editingMerchantRule = null
            },
            onSave = { rule ->
                viewModel.saveMerchantRule(rule)
                showMerchantRuleEditor = false
                editingMerchantRule = null
            }
        )
    }
}

@Composable
private fun PermissionAndGuideCard(granted: Boolean, onOpenAppInfo: () -> Unit, onOpenListenerSettings: () -> Unit) {
    val colors = StrataTheme.colors
    FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector =
                        if (granted) Icons.Rounded.CheckCircleOutline else Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = if (granted) colors.radarOk else colors.radarWarn
                    )
                    Text(
                        text =
                        stringResource(
                            if (granted) R.string.push_status_active else R.string.push_status_disabled
                        ),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                }
                StrataBadge(
                    text = stringResource(R.string.push_badge_on_device),
                    containerColor = colors.accentBrand.copy(alpha = 0.14f),
                    contentColor = colors.accentBrand
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Rounded.Security, null, tint = colors.textMuted, modifier = Modifier.size(16.dp))
                Text(
                    text = stringResource(R.string.push_privacy_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
            }

            if (!granted) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.bgElevated,
                    border = BorderStroke(1.dp, colors.borderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.push_guide_title),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                        Text(
                            text = stringResource(R.string.push_guide_step1),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                        Text(
                            text = stringResource(R.string.push_guide_step2),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StrataSecondaryButton(
                    text = stringResource(R.string.push_btn_app_info),
                    onClick = onOpenAppInfo,
                    modifier = Modifier.weight(1f)
                )
                StrataPrimaryButton(
                    text = stringResource(R.string.push_btn_notif_access),
                    onClick = onOpenListenerSettings,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ControlsAndBanksCard(
    settings: PushCaptureSettings,
    onAutoCaptureChange: (Boolean) -> Unit,
    onNotifyChange: (Boolean) -> Unit,
    onRemoveCustomPackage: (String) -> Unit
) {
    val colors = StrataTheme.colors
    val isRu = Locale.getDefault().language.startsWith("ru")
    val switchColors =
        SwitchDefaults.colors(
            checkedThumbColor = colors.textOnAccent,
            checkedTrackColor = colors.accentBrand,
            uncheckedThumbColor = colors.textMuted,
            uncheckedTrackColor = colors.bgElevated,
            uncheckedBorderColor = colors.borderStrong
        )

    FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.push_toggle_enabled),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textPrimary
                    )
                    Text(
                        text = stringResource(R.string.push_toggle_enabled_desc),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted
                    )
                }
                Switch(
                    checked = settings.autoCaptureEnabled,
                    onCheckedChange = onAutoCaptureChange,
                    colors = switchColors
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.push_toggle_notify),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textPrimary
                    )
                    Text(
                        text = stringResource(R.string.push_toggle_notify_desc),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted
                    )
                }
                Switch(
                    checked = settings.notifyOnDraft,
                    onCheckedChange = onNotifyChange,
                    colors = switchColors
                )
            }

            Text(
                text = stringResource(R.string.push_supported_banks),
                style = MaterialTheme.typography.labelLarge,
                color = colors.textSecondary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                BankSource.NAMED_BANKS.forEach { bank ->
                    StrataBadge(
                        text = if (isRu) bank.displayNameRu else bank.displayNameEn,
                        containerColor = colors.bgElevated,
                        contentColor = colors.textPrimary
                    )
                }
                StrataBadge(
                    text = stringResource(R.string.push_sms_badge),
                    containerColor = colors.bgElevated,
                    contentColor = colors.textSecondary
                )
                StrataBadge(
                    text = stringResource(R.string.push_heuristic_badge),
                    containerColor = colors.bgElevated,
                    contentColor = colors.textSecondary
                )
            }

            if (settings.customPackages.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.push_custom_packages),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textSecondary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    settings.customPackages.sorted().forEach { pkg ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = colors.bgElevated,
                            border = BorderStroke(1.dp, colors.borderSubtle)
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = pkg,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                IconButton(
                                    onClick = { onRemoveCustomPackage(pkg) },
                                    modifier = Modifier.size(22.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = null,
                                        tint = colors.textMuted,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ParserTesterCard(
    feedback: PushTesterFeedback?,
    onRunPreview: (BankSource, String, String) -> Unit,
    onCreateDraft: (BankSource, String, String) -> Unit
) {
    val colors = StrataTheme.colors
    val isRu = Locale.getDefault().language.startsWith("ru")
    var selectedBank by remember { mutableStateOf(BankSource.SBER) }
    var title by remember { mutableStateOf("900") }
    var text by remember {
        mutableStateOf("MIR-4821 15:42 Покупка 640,50р ПЯТЕРОЧКА Баланс: 14 200р")
    }

    FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = stringResource(R.string.push_tester_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                BankSource.entries.forEach { bank ->
                    StrataSegmentedPill(
                        label = if (isRu) bank.displayNameRu else bank.displayNameEn,
                        selected = selectedBank == bank,
                        onClick = { selectedBank = bank }
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TextButton(
                    onClick = {
                        selectedBank = BankSource.SBER
                        title = "900"
                        text = "MIR-4821 15:42 Покупка 640,50р ПЯТЕРОЧКА Баланс: 14 200р"
                    }
                ) { Text(stringResource(R.string.push_sample_sber), color = colors.accentBrand) }
                TextButton(
                    onClick = {
                        selectedBank = BankSource.ALFA
                        title = "Альфа-Банк"
                        text = "Зачисление 1 250 ₽ · Кэшбэк за ноябрь на счёт *9901"
                    }
                ) { Text(stringResource(R.string.push_sample_alfa), color = colors.accentBrand) }
                TextButton(
                    onClick = {
                        selectedBank = BankSource.TBANK
                        title = "Т-Банк"
                        text = "Покупка, карта *4812. 1 490 ₽. ВкусВилл. Доступно 25 300 ₽"
                    }
                ) { Text(stringResource(R.string.push_sample_tbank), color = colors.accentBrand) }
                TextButton(
                    onClick = {
                        selectedBank = BankSource.VTB
                        title = "1000"
                        text = "Покупка 890,50р *7712 ЛЕНТА Баланс 15 000р"
                    }
                ) { Text(stringResource(R.string.push_sample_vtb), color = colors.accentBrand) }
                TextButton(
                    onClick = {
                        selectedBank = BankSource.OZON
                        title = "Озон Банк"
                        text = "Оплата 2\u202F499 ₽ · OZON · карта ••1122"
                    }
                ) { Text(stringResource(R.string.push_sample_ozon), color = colors.accentBrand) }
                TextButton(
                    onClick = {
                        selectedBank = BankSource.YANDEX_PAY
                        title = "Яндекс Пэй"
                        text = "Покупка 540 ₽ Карта Пэй *3390 Яндекс Лавка"
                    }
                ) { Text(stringResource(R.string.push_sample_yandex), color = colors.accentBrand) }
                TextButton(
                    onClick = {
                        selectedBank = BankSource.RAIFFEISEN
                        title = "Raiffeisen"
                        text = "Pokupka 1 850.00 RUR; Karta *9102; YANDEX.EDA; Dostupno 32 100.00 RUR"
                    }
                ) { Text(stringResource(R.string.push_sample_raif), color = colors.accentBrand) }
                TextButton(
                    onClick = {
                        selectedBank = BankSource.OTP
                        title = "OTP Bank"
                        text = "Оплата 499.00 RUB по карте *3104 Cofix"
                    }
                ) { Text(stringResource(R.string.push_sample_otp), color = colors.accentBrand) }
                TextButton(
                    onClick = {
                        selectedBank = BankSource.SBER
                        title = "900"
                        text = "Никому не сообщайте код 482910 для входа в СберБанк Онлайн"
                    }
                ) { Text(stringResource(R.string.push_sample_otp_code), color = colors.radarWarn) }
            }

            StrataTextField(
                value = title,
                onValueChange = { title = it },
                label = stringResource(R.string.push_tester_sender_label),
                singleLine = true
            )
            StrataTextField(
                value = text,
                onValueChange = { text = it },
                label = stringResource(R.string.push_tester_body_label),
                singleLine = false
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StrataSecondaryButton(
                    text = stringResource(R.string.push_tester_preview),
                    onClick = { onRunPreview(selectedBank, title, text) },
                    modifier = Modifier.weight(1f)
                )
                StrataPrimaryButton(
                    text = stringResource(R.string.push_tester_create_draft),
                    onClick = { onCreateDraft(selectedBank, title, text) },
                    modifier = Modifier.weight(1f)
                )
            }

            if (feedback != null) {
                val (badgeLabel, badgeColor) =
                    when {
                        feedback.otpBlocked -> stringResource(R.string.push_result_otp_blocked) to colors.radarWarn
                        feedback.status == InspectorEntryStatus.PARSED_DRAFT ->
                            stringResource(
                                if (feedback.createdTxId != null) {
                                    R.string.push_result_created
                                } else {
                                    R.string.push_result_parsed
                                }
                            ) to colors.radarOk
                        feedback.status == InspectorEntryStatus.DUPLICATE ->
                            stringResource(R.string.push_result_duplicate) to colors.radarWarn
                        feedback.status == InspectorEntryStatus.DECLINED ->
                            stringResource(R.string.push_result_declined) to colors.moneyExpense
                        else -> stringResource(R.string.push_result_ignored) to colors.textMuted
                    }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = badgeColor.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = badgeLabel,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = badgeColor
                        )
                        if (!feedback.summary.isNullOrBlank()) {
                            Text(
                                text = feedback.summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textPrimary
                            )
                        }
                        val meta =
                            listOfNotNull(feedback.accountName, feedback.categoryName).joinToString(" · ")
                        if (meta.isNotBlank()) {
                            Text(
                                text = meta,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InspectorEntryCard(entry: InspectedNotification, isCustomPackage: Boolean, onAddPackage: () -> Unit) {
    val colors = StrataTheme.colors
    val timeStr =
        remember(entry.timestampMs) {
            SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(entry.timestampMs))
        }
    val (statusLabel, statusColor) =
        when (entry.status) {
            InspectorEntryStatus.PARSED_DRAFT -> stringResource(R.string.push_status_draft) to colors.radarOk
            InspectorEntryStatus.DUPLICATE -> stringResource(R.string.push_status_duplicate) to colors.radarWarn
            InspectorEntryStatus.DECLINED -> stringResource(R.string.push_status_declined) to colors.moneyExpense
            InspectorEntryStatus.UNRECOGNIZED_BANK_PACKAGE ->
                stringResource(R.string.push_status_unknown_pkg) to colors.radarWarn
            InspectorEntryStatus.IGNORED_NON_TX -> stringResource(R.string.push_status_ignored) to colors.textMuted
        }

    FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                StrataBadge(
                    text = statusLabel,
                    containerColor = statusColor.copy(alpha = 0.14f),
                    contentColor = statusColor
                )
                Text(
                    text = timeStr,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted
                )
            }
            Text(
                text = entry.packageName,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (entry.title.isNotBlank()) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
            }
            if (entry.text.isNotBlank()) {
                Text(
                    text = entry.text,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
            if (!entry.parsedSummary.isNullOrBlank()) {
                Text(
                    text = entry.parsedSummary,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.accentBrand
                )
            }
            if (entry.status == InspectorEntryStatus.UNRECOGNIZED_BANK_PACKAGE && !isCustomPackage) {
                TextButton(onClick = onAddPackage) {
                    Icon(Icons.Rounded.Add, null, tint = colors.accentBrand, modifier = Modifier.size(16.dp))
                    Text(
                        text = " ${stringResource(R.string.push_add_package)}",
                        color = colors.accentBrand
                    )
                }
            }
        }
    }
}
