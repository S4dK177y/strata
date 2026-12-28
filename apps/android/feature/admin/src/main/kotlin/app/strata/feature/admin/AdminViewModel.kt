package app.strata.feature.admin

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.strata.core.network.AdminStoryDto
import app.strata.core.network.AdminTelemetryDto
import app.strata.core.network.CreateInviteCodeRequestDto
import app.strata.core.network.CreateStoryRequestDto
import app.strata.core.network.FeatureFlagDto
import app.strata.core.network.InviteCodeDto
import app.strata.core.network.StorySlideInputDto
import app.strata.core.network.StrataApiClient
import app.strata.core.network.UpdateFeatureFlagRequestDto
import app.strata.core.network.UpdateInviteCodeRequestDto
import app.strata.core.network.UpdateStoryRequestDto
import app.strata.core.network.createAdminInvite
import app.strata.core.network.createAdminStory
import app.strata.core.network.createAdminStorySlide
import app.strata.core.network.deleteAdminInvite
import app.strata.core.network.deleteAdminStory
import app.strata.core.network.deleteAdminStorySlide
import app.strata.core.network.getAdminFeatureFlags
import app.strata.core.network.getAdminInvites
import app.strata.core.network.getAdminStories
import app.strata.core.network.getAdminTelemetry
import app.strata.core.network.suspendRunCatching
import app.strata.core.network.updateAdminFeatureFlag
import app.strata.core.network.updateAdminInvite
import app.strata.core.network.updateAdminStory
import app.strata.core.network.uploadAdminStoryMedia
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class AdminUiState(
    val loading: Boolean = false,
    val error: String? = null,
    val statusMessage: String? = null,
    val telemetry: AdminTelemetryDto? = null,
    val invites: List<InviteCodeDto> = emptyList(),
    val flags: List<FeatureFlagDto> = emptyList(),
    val stories: List<AdminStoryDto> = emptyList(),
    val uploadingMedia: Boolean = false
)

@HiltViewModel
class AdminViewModel
@Inject
constructor(
    @param:ApplicationContext private val context: Context,
    private val apiClient: StrataApiClient
) : ViewModel() {
    private val _state = MutableStateFlow(AdminUiState())
    val state: StateFlow<AdminUiState> = _state.asStateFlow()

    fun refreshAll() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            suspendRunCatching {
                val telemetry = apiClient.getAdminTelemetry().telemetry
                val invites = apiClient.getAdminInvites().invites
                val flags = apiClient.getAdminFeatureFlags().flags
                val stories = apiClient.getAdminStories().stories
                AdminUiState(
                    loading = false,
                    telemetry = telemetry,
                    invites = invites,
                    flags = flags,
                    stories = stories
                )
            }.onSuccess { next ->
                _state.value = next
            }.onFailure { err ->
                _state.update { it.copy(loading = false, error = err.message ?: "Admin API error") }
            }
        }
    }

    fun clearStatus() {
        _state.update { it.copy(statusMessage = null, error = null) }
    }

    fun createInvite(code: String?, maxUses: Int?, note: String?) {
        runAdminOp {
            apiClient.createAdminInvite(
                CreateInviteCodeRequestDto(
                    code = code?.takeIf { it.isNotBlank() },
                    maxUses = maxUses,
                    note = note?.takeIf { it.isNotBlank() },
                    isActive = true
                )
            )
            refreshAll()
        }
    }

    fun toggleInvite(invite: InviteCodeDto) {
        runAdminOp {
            apiClient.updateAdminInvite(invite.id, UpdateInviteCodeRequestDto(isActive = !invite.isActive))
            refreshAll()
        }
    }

    fun deleteInvite(id: String) {
        runAdminOp {
            apiClient.deleteAdminInvite(id)
            refreshAll()
        }
    }

    fun updateFlag(
        key: String,
        enabled: Boolean? = null,
        adminPreview: Boolean? = null,
        startsAt: String? = null,
        endsAt: String? = null
    ) {
        runAdminOp {
            apiClient.updateAdminFeatureFlag(
                key,
                UpdateFeatureFlagRequestDto(
                    enabled = enabled,
                    adminPreview = adminPreview,
                    startsAt = startsAt,
                    endsAt = endsAt
                )
            )
            refreshAll()
        }
    }

    fun createStory(
        slug: String,
        titleRu: String,
        titleEn: String,
        coverUrl: String?,
        isPublished: Boolean,
        adminPreview: Boolean
    ) {
        runAdminOp {
            apiClient.createAdminStory(
                CreateStoryRequestDto(
                    slug = slug.trim().lowercase(),
                    titleRu = titleRu.trim(),
                    titleEn = titleEn.trim(),
                    coverImageUrl = coverUrl?.takeIf { it.isNotBlank() },
                    isPublished = isPublished,
                    adminPreview = adminPreview
                )
            )
            refreshAll()
        }
    }

    fun toggleStoryPublished(story: AdminStoryDto) {
        runAdminOp {
            apiClient.updateAdminStory(story.id, UpdateStoryRequestDto(isPublished = !story.isPublished))
            refreshAll()
        }
    }

    fun deleteStory(id: String) {
        runAdminOp {
            apiClient.deleteAdminStory(id)
            refreshAll()
        }
    }

    fun addSlide(
        storyId: String,
        titleRu: String,
        titleEn: String,
        bodyRu: String,
        bodyEn: String,
        mediaUrl: String?,
        ctaHref: String?
    ) {
        runAdminOp {
            apiClient.createAdminStorySlide(
                storyId,
                StorySlideInputDto(
                    titleRu = titleRu.trim(),
                    titleEn = titleEn.trim(),
                    bodyRu = bodyRu.trim(),
                    bodyEn = bodyEn.trim(),
                    mediaUrl = mediaUrl?.takeIf { it.isNotBlank() },
                    ctaHref = ctaHref?.takeIf { it.isNotBlank() }
                )
            )
            refreshAll()
        }
    }

    fun deleteSlide(storyId: String, slideId: String) {
        runAdminOp {
            apiClient.deleteAdminStorySlide(storyId, slideId)
            refreshAll()
        }
    }

    fun uploadMedia(uri: Uri, onUploaded: (String) -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(uploadingMedia = true, error = null) }
            suspendRunCatching {
                val (bytes, mimeType, fileName) =
                    withContext(Dispatchers.IO) {
                        val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
                        val data =
                            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                                ?: error("Cannot read selected image")
                        require(data.size <= MAX_MEDIA_BYTES) { "Image exceeds 5 MB limit" }
                        val ext =
                            when (mime.lowercase()) {
                                "image/png" -> "png"
                                "image/webp" -> "webp"
                                "image/avif" -> "avif"
                                else -> "jpg"
                            }
                        Triple(data, mime, "story-upload.$ext")
                    }
                apiClient.uploadAdminStoryMedia(bytes, fileName, mimeType).url
            }.onSuccess { url ->
                _state.update { it.copy(uploadingMedia = false) }
                onUploaded(url)
            }.onFailure { err ->
                _state.update { it.copy(uploadingMedia = false, error = err.message ?: "Upload failed") }
            }
        }
    }

    private fun runAdminOp(block: suspend () -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            suspendRunCatching { block() }
                .onFailure { err ->
                    _state.update { it.copy(loading = false, error = err.message ?: "Operation failed") }
                }
        }
    }

    private companion object {
        const val MAX_MEDIA_BYTES = 5 * 1024 * 1024
    }
}
