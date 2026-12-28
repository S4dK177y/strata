package app.strata.feature.admin

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.strata.core.designsystem.FrostedGlassCard
import app.strata.core.designsystem.StrataBadge
import app.strata.core.designsystem.StrataPrimaryButton
import app.strata.core.designsystem.StrataSecondaryButton
import app.strata.core.designsystem.StrataSegmentedPill
import app.strata.core.designsystem.StrataTextField
import app.strata.core.designsystem.StrataTheme
import app.strata.core.network.AdminStoryDto
import app.strata.core.network.AdminTelemetryDto
import app.strata.core.network.FeatureFlagDto
import app.strata.core.network.InviteCodeDto

@Composable
fun AdminScreen(
    isAdmin: Boolean,
    aal: String,
    onBack: () -> Unit,
    onOpenSecurity: () -> Unit,
    viewModel: AdminViewModel = hiltViewModel()
) {
    BackHandler(onBack = onBack)
    val colors = StrataTheme.colors
    val state by viewModel.state.collectAsStateWithLifecycle()
    var selectedTab by remember { mutableIntStateOf(0) }
    var showCreateInvite by remember { mutableStateOf(false) }
    var showCreateStory by remember { mutableStateOf(false) }
    var activeStoryForSlides by remember { mutableStateOf<AdminStoryDto?>(null) }

    // Fail-closed stealth guard: non-admins never see admin UI
    if (!isAdmin) {
        LaunchedEffect(Unit) { onBack() }
        return
    }

    LaunchedEffect(aal) {
        if (aal == "aal2") {
            viewModel.refreshAll()
        }
    }

    Column(modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.adm_back), tint = colors.textPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.adm_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
                Text(
                    text = stringResource(R.string.adm_subtitle),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted
                )
            }
            if (aal == "aal2") {
                IconButton(onClick = viewModel::refreshAll) {
                    Icon(Icons.Rounded.Refresh, stringResource(R.string.adm_refresh), tint = colors.accentBrand)
                }
            }
        }

        if (aal != "aal2") {
            Box(modifier = Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Rounded.Lock, null, tint = colors.radarWarn, modifier = Modifier.size(36.dp))
                        Text(
                            text = stringResource(R.string.adm_mfa_required_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        Text(
                            text = stringResource(R.string.adm_mfa_required_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                        StrataPrimaryButton(
                            text = stringResource(R.string.adm_open_security),
                            onClick = onOpenSecurity
                        )
                    }
                }
            }
            return
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                R.string.adm_tab_telemetry,
                R.string.adm_tab_invites,
                R.string.adm_tab_flags,
                R.string.adm_tab_stories
            ).forEachIndexed { idx, labelRes ->
                StrataSegmentedPill(
                    label = stringResource(labelRes),
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (!state.error.isNullOrBlank()) {
            Text(
                text = state.error.orEmpty(),
                style = MaterialTheme.typography.labelSmall,
                color = colors.moneyExpense,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }

        if (state.loading && state.telemetry == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = colors.accentBrand)
            }
        } else {
            when (selectedTab) {
                0 -> TelemetryTab(state.telemetry)
                1 -> InvitesTab(
                    invites = state.invites,
                    onCreate = { showCreateInvite = true },
                    onToggle = viewModel::toggleInvite,
                    onDelete = viewModel::deleteInvite
                )
                2 -> FlagsTab(
                    flags = state.flags,
                    onUpdateFlag = viewModel::updateFlag
                )
                else -> StoriesTab(
                    stories = state.stories,
                    onCreateStory = { showCreateStory = true },
                    onTogglePublish = viewModel::toggleStoryPublished,
                    onManageSlides = { activeStoryForSlides = it },
                    onDeleteStory = viewModel::deleteStory
                )
            }
        }
    }

    if (showCreateInvite) {
        CreateInviteDialog(
            onDismiss = { showCreateInvite = false },
            onCreate = { code, maxUses, note ->
                showCreateInvite = false
                viewModel.createInvite(code, maxUses, note)
            }
        )
    }

    if (showCreateStory) {
        CreateStoryDialog(
            uploading = state.uploadingMedia,
            onUploadMedia = { uri, cb -> viewModel.uploadMedia(uri, cb) },
            onDismiss = { showCreateStory = false },
            onCreate = { slug, titleRu, titleEn, coverUrl, pub, preview ->
                showCreateStory = false
                viewModel.createStory(slug, titleRu, titleEn, coverUrl, pub, preview)
            }
        )
    }

    val storyForSlides =
        activeStoryForSlides?.let { cur -> state.stories.firstOrNull { it.id == cur.id } ?: cur }
    if (storyForSlides != null) {
        StorySlidesDialog(
            story = storyForSlides,
            uploading = state.uploadingMedia,
            onUploadMedia = { uri, cb -> viewModel.uploadMedia(uri, cb) },
            onAddSlide = { tRu, tEn, bRu, bEn, mediaUrl, ctaHref ->
                viewModel.addSlide(storyForSlides.id, tRu, tEn, bRu, bEn, mediaUrl, ctaHref)
            },
            onDeleteSlide = { slideId -> viewModel.deleteSlide(storyForSlides.id, slideId) },
            onDismiss = { activeStoryForSlides = null }
        )
    }
}

@Composable
private fun TelemetryTab(telemetry: AdminTelemetryDto?) {
    val colors = StrataTheme.colors
    if (telemetry == null) return
    val items =
        listOf(
            stringResource(R.string.adm_tel_users) to telemetry.totalUsers,
            stringResource(R.string.adm_tel_onboarded) to telemetry.onboardedUsers,
            stringResource(R.string.adm_tel_invited) to telemetry.invitedUsers,
            stringResource(R.string.adm_tel_accounts) to telemetry.totalAccounts,
            stringResource(R.string.adm_tel_txs) to telemetry.totalTransactions,
            stringResource(R.string.adm_tel_txs_30d) to telemetry.transactionsLast30d,
            stringResource(R.string.adm_tel_goals) to telemetry.totalGoals,
            stringResource(R.string.adm_tel_debts) to telemetry.totalDebts,
            stringResource(R.string.adm_tel_invites) to telemetry.activeInvites,
            stringResource(R.string.adm_tel_views) to telemetry.storyViewsTotal
        )
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(items.chunked(2)) { pair ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { (label, value) ->
                    FrostedGlassCard(modifier = Modifier.weight(1f)) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = value.toString(),
                                style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InvitesTab(
    invites: List<InviteCodeDto>,
    onCreate: () -> Unit,
    onToggle: (InviteCodeDto) -> Unit,
    onDelete: (String) -> Unit
) {
    val colors = StrataTheme.colors
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "add_invite") {
            StrataPrimaryButton(text = stringResource(R.string.adm_invite_create), onClick = onCreate)
        }
        items(invites, key = { it.id }) { invite ->
            FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = invite.code,
                            style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        val maxLabel = invite.maxUses?.toString() ?: "∞"
                        Text(
                            text = "${invite.usedCount} / $maxLabel" +
                                (invite.note?.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted
                        )
                    }
                    Switch(
                        checked = invite.isActive,
                        onCheckedChange = { onToggle(invite) },
                        colors = adminSwitchColors()
                    )
                    IconButton(onClick = { onDelete(invite.id) }) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            stringResource(R.string.adm_delete_invite),
                            tint = colors.moneyExpense
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FlagsTab(
    flags: List<FeatureFlagDto>,
    onUpdateFlag: (String, Boolean?, Boolean?, String?, String?) -> Unit
) {
    val colors = StrataTheme.colors
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(flags, key = { it.key }) { flag ->
            FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = flag.key,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(stringResource(R.string.adm_flag_enabled), color = colors.textSecondary)
                        Switch(
                            checked = flag.enabled,
                            onCheckedChange = { onUpdateFlag(flag.key, it, null, null, null) },
                            colors = adminSwitchColors()
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(stringResource(R.string.adm_flag_preview), color = colors.textSecondary)
                        Switch(
                            checked = flag.adminPreview,
                            onCheckedChange = { onUpdateFlag(flag.key, null, it, null, null) },
                            colors = adminSwitchColors()
                        )
                    }
                    if (!flag.startsAt.isNullOrBlank() || !flag.endsAt.isNullOrBlank()) {
                        Text(
                            text = "${flag.startsAt.orEmpty()} → ${flag.endsAt.orEmpty()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StoriesTab(
    stories: List<AdminStoryDto>,
    onCreateStory: () -> Unit,
    onTogglePublish: (AdminStoryDto) -> Unit,
    onManageSlides: (AdminStoryDto) -> Unit,
    onDeleteStory: (String) -> Unit
) {
    val colors = StrataTheme.colors
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "add_story") {
            StrataPrimaryButton(text = stringResource(R.string.adm_story_create), onClick = onCreateStory)
        }
        items(stories, key = { it.id }) { story ->
            FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = story.titleRu.ifBlank { story.titleEn },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = "${story.slug} · ${story.slides.size} slides",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textMuted
                            )
                        }
                        StrataBadge(
                            text =
                            stringResource(
                                if (story.isPublished) R.string.adm_published else R.string.adm_draft
                            ),
                            containerColor =
                            if (story.isPublished) {
                                colors.radarOk.copy(alpha = 0.14f)
                            } else {
                                colors.radarWarn.copy(alpha = 0.14f)
                            },
                            contentColor = if (story.isPublished) colors.radarOk else colors.radarWarn
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StrataSecondaryButton(
                            text = stringResource(R.string.adm_slides_btn),
                            onClick = { onManageSlides(story) },
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { onTogglePublish(story) }) {
                            Text(
                                stringResource(if (story.isPublished) R.string.adm_unpublish else R.string.adm_publish),
                                color = colors.accentBrand
                            )
                        }
                        IconButton(onClick = { onDeleteStory(story.id) }) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                stringResource(R.string.adm_delete_story),
                                tint = colors.moneyExpense
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CreateInviteDialog(onDismiss: () -> Unit, onCreate: (String?, Int?, String?) -> Unit) {
    val colors = StrataTheme.colors
    var code by remember { mutableStateOf("") }
    var maxUses by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.bgSurface,
        title = { Text(stringResource(R.string.adm_invite_create), color = colors.textPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                StrataTextField(value = code, onValueChange = { code = it }, label = "Code (optional)")
                StrataTextField(
                    value = maxUses,
                    onValueChange = { maxUses = it.filter(Char::isDigit) },
                    label = "Max uses (empty = ∞)"
                )
                StrataTextField(value = note, onValueChange = { note = it }, label = "Note")
            }
        },
        confirmButton = {
            TextButton(onClick = { onCreate(code, maxUses.toIntOrNull(), note) }) {
                Text(stringResource(R.string.adm_create), color = colors.accentBrand)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.adm_cancel), color = colors.textSecondary)
            }
        }
    )
}

@Composable
private fun CreateStoryDialog(
    uploading: Boolean,
    onUploadMedia: (android.net.Uri, (String) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    onCreate: (String, String, String, String?, Boolean, Boolean) -> Unit
) {
    val colors = StrataTheme.colors
    var slug by remember { mutableStateOf("") }
    var titleRu by remember { mutableStateOf("") }
    var titleEn by remember { mutableStateOf("") }
    var coverUrl by remember { mutableStateOf("") }
    var published by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf(true) }

    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) {
                onUploadMedia(uri) { coverUrl = it }
            }
        }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.bgSurface,
        title = { Text(stringResource(R.string.adm_story_create), color = colors.textPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StrataTextField(value = slug, onValueChange = { slug = it }, label = "slug (e.g. spring-update)")
                StrataTextField(value = titleRu, onValueChange = { titleRu = it }, label = "Title RU")
                StrataTextField(value = titleEn, onValueChange = { titleEn = it }, label = "Title EN")
                StrataTextField(value = coverUrl, onValueChange = { coverUrl = it }, label = "Cover URL (https)")
                TextButton(
                    onClick = {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    enabled = !uploading
                ) {
                    Icon(Icons.Rounded.Image, null, modifier = Modifier.size(16.dp))
                    Text(if (uploading) " Uploading…" else " Upload cover (stories-media)")
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.adm_published), color = colors.textSecondary)
                    Switch(checked = published, onCheckedChange = { published = it }, colors = adminSwitchColors())
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.adm_flag_preview), color = colors.textSecondary)
                    Switch(checked = preview, onCheckedChange = { preview = it }, colors = adminSwitchColors())
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (slug.isNotBlank() && titleRu.isNotBlank() && titleEn.isNotBlank()) {
                        onCreate(slug, titleRu, titleEn, coverUrl, published, preview)
                    }
                }
            ) {
                Text(stringResource(R.string.adm_create), color = colors.accentBrand)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.adm_cancel), color = colors.textSecondary)
            }
        }
    )
}

@Composable
private fun StorySlidesDialog(
    story: AdminStoryDto,
    uploading: Boolean,
    onUploadMedia: (android.net.Uri, (String) -> Unit) -> Unit,
    onAddSlide: (String, String, String, String, String?, String?) -> Unit,
    onDeleteSlide: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = StrataTheme.colors
    var tRu by remember { mutableStateOf("") }
    var tEn by remember { mutableStateOf("") }
    var bRu by remember { mutableStateOf("") }
    var bEn by remember { mutableStateOf("") }
    var mediaUrl by remember { mutableStateOf("") }
    var ctaHref by remember { mutableStateOf("") }

    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) onUploadMedia(uri) { mediaUrl = it }
        }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.bgSurface,
        title = { Text("${story.slug} · Slides", color = colors.textPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                story.slides.forEach { slide ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${slide.slideOrder + 1}. ${slide.titleRu.ifBlank { slide.titleEn }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        IconButton(onClick = { onDeleteSlide(slide.id) }, modifier = Modifier.size(28.dp)) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                stringResource(R.string.adm_delete_slide),
                                tint = colors.moneyExpense
                            )
                        }
                    }
                }
                StrataTextField(value = tRu, onValueChange = { tRu = it }, label = "Slide Title RU")
                StrataTextField(value = tEn, onValueChange = { tEn = it }, label = "Slide Title EN")
                StrataTextField(value = bRu, onValueChange = { bRu = it }, label = "Body RU")
                StrataTextField(value = bEn, onValueChange = { bEn = it }, label = "Body EN")
                StrataTextField(value = ctaHref, onValueChange = { ctaHref = it }, label = "CTA (/plans or https)")
                TextButton(
                    onClick = {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    enabled = !uploading
                ) {
                    Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                    Text(if (uploading) " Uploading…" else " Upload image")
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (tRu.isNotBlank() && tEn.isNotBlank()) {
                        onAddSlide(tRu, tEn, bRu, bEn, mediaUrl, ctaHref)
                        tRu = ""
                        tEn = ""
                        bRu = ""
                        bEn = ""
                        mediaUrl = ""
                        ctaHref = ""
                    }
                }
            ) {
                Text("Add slide", color = colors.accentBrand)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.adm_close), color = colors.textSecondary)
            }
        }
    )
}

@Composable
private fun adminSwitchColors() = SwitchDefaults.colors(
    checkedThumbColor = StrataTheme.colors.textOnAccent,
    checkedTrackColor = StrataTheme.colors.accentBrand,
    uncheckedThumbColor = StrataTheme.colors.textMuted,
    uncheckedTrackColor = StrataTheme.colors.bgElevated,
    uncheckedBorderColor = StrataTheme.colors.borderStrong
)
