package app.strata.core.network

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// --- Security & Sessions ---

@Serializable
data class ActiveSessionDto(
    val id: String,
    @SerialName("is_current") val isCurrent: Boolean = false,
    @SerialName("device_type") val deviceType: String = "unknown",
    @SerialName("device_label") val deviceLabel: String = "Device",
    val browser: String? = null,
    val os: String? = null,
    val ip: String? = null,
    val aal: String? = null,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("last_active_at") val lastActiveAt: String = "",
    @SerialName("not_after") val notAfter: String? = null
)

@Serializable
data class SessionListResponseDto(
    val sessions: List<ActiveSessionDto> = emptyList(),
    @SerialName("current_session_id") val currentSessionId: String? = null
)

@Serializable
data class RevokeSessionResponseDto(
    val revoked: Boolean = true,
    @SerialName("session_id") val sessionId: String = "",
    @SerialName("signed_out_current") val signedOutCurrent: Boolean = false
)

@Serializable
data class RevokeOtherSessionsResponseDto(@SerialName("revoked_count") val revokedCount: Int = 0)

@Serializable
data class VerifyPasswordRequestDto(val password: String)

@Serializable
data class VerifyPasswordResponseDto(val verified: Boolean = true)

@Serializable
data class DeleteAccountRequestDto(val password: String, @SerialName("totp_code") val totpCode: String? = null)

@Serializable
data class DeleteAccountResponseDto(val deleted: Boolean = true)

// --- Stories ---

@Serializable
data class StorySlideDto(
    val id: String,
    @SerialName("story_id") val storyId: String,
    @SerialName("slide_order") val slideOrder: Int = 0,
    @SerialName("title_ru") val titleRu: String = "",
    @SerialName("title_en") val titleEn: String = "",
    @SerialName("body_ru") val bodyRu: String = "",
    @SerialName("body_en") val bodyEn: String = "",
    @SerialName("media_url") val mediaUrl: String? = null,
    @SerialName("cta_label_ru") val ctaLabelRu: String? = null,
    @SerialName("cta_label_en") val ctaLabelEn: String? = null,
    @SerialName("cta_href") val ctaHref: String? = null,
    @SerialName("accent_token") val accentToken: String? = null,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = ""
)

@Serializable
data class StoryFeedItemDto(
    val id: String,
    val slug: String,
    @SerialName("title_ru") val titleRu: String = "",
    @SerialName("title_en") val titleEn: String = "",
    @SerialName("cover_image_url") val coverImageUrl: String? = null,
    @SerialName("badge_ru") val badgeRu: String? = null,
    @SerialName("badge_en") val badgeEn: String? = null,
    @SerialName("is_published") val isPublished: Boolean = false,
    @SerialName("admin_preview") val adminPreview: Boolean = false,
    @SerialName("starts_at") val startsAt: String? = null,
    @SerialName("ends_at") val endsAt: String? = null,
    @SerialName("sort_order") val sortOrder: Int = 0,
    val slides: List<StorySlideDto> = emptyList(),
    @SerialName("is_viewed") val isViewed: Boolean = false,
    @SerialName("viewed_at") val viewedAt: String? = null,
    @SerialName("is_admin_preview") val isAdminPreview: Boolean = false
)

@Serializable
data class StoriesFeedResponseDto(val enabled: Boolean = false, val stories: List<StoryFeedItemDto> = emptyList())

@Serializable
data class StoryViewResponseDto(
    @SerialName("story_id") val storyId: String,
    @SerialName("viewed_at") val viewedAt: String
)

// --- Admin ---

@Serializable
data class AdminTelemetryDto(
    @SerialName("total_users") val totalUsers: Int = 0,
    @SerialName("onboarded_users") val onboardedUsers: Int = 0,
    @SerialName("invited_users") val invitedUsers: Int = 0,
    @SerialName("total_accounts") val totalAccounts: Int = 0,
    @SerialName("total_transactions") val totalTransactions: Int = 0,
    @SerialName("transactions_last_30d") val transactionsLast30d: Int = 0,
    @SerialName("total_goals") val totalGoals: Int = 0,
    @SerialName("total_debts") val totalDebts: Int = 0,
    @SerialName("active_invites") val activeInvites: Int = 0,
    @SerialName("story_views_total") val storyViewsTotal: Int = 0,
    @SerialName("generated_at") val generatedAt: String = ""
)

@Serializable
data class AdminTelemetryResponseDto(val telemetry: AdminTelemetryDto)

@Serializable
data class InviteCodeDto(
    val id: String,
    val code: String,
    @SerialName("max_uses") val maxUses: Int? = null,
    @SerialName("used_count") val usedCount: Int = 0,
    @SerialName("expires_at") val expiresAt: String? = null,
    val note: String? = null,
    @SerialName("is_active") val isActive: Boolean = true,
    @SerialName("created_at") val createdAt: String = ""
)

@Serializable
data class InviteCodeListResponseDto(val invites: List<InviteCodeDto> = emptyList())

@Serializable
data class InviteCodeResponseDto(val invite: InviteCodeDto)

@Serializable
data class CreateInviteCodeRequestDto(
    val code: String? = null,
    @SerialName("max_uses") val maxUses: Int? = null,
    @SerialName("expires_at") val expiresAt: String? = null,
    val note: String? = null,
    @SerialName("is_active") val isActive: Boolean = true
)

@Serializable
data class UpdateInviteCodeRequestDto(
    @SerialName("max_uses") val maxUses: Int? = null,
    val note: String? = null,
    @SerialName("is_active") val isActive: Boolean? = null
)

@Serializable
data class DeletedInviteResponseDto(val id: String, val deleted: Boolean = true)

@Serializable
data class AdminFeatureFlagsResponseDto(val flags: List<FeatureFlagDto> = emptyList())

@Serializable
data class AdminFeatureFlagResponseDto(val flag: FeatureFlagDto)

@Serializable
data class UpdateFeatureFlagRequestDto(
    val enabled: Boolean? = null,
    @SerialName("admin_preview") val adminPreview: Boolean? = null,
    @SerialName("starts_at") val startsAt: String? = null,
    @SerialName("ends_at") val endsAt: String? = null
)

@Serializable
data class AdminStoryDto(
    val id: String,
    val slug: String,
    @SerialName("title_ru") val titleRu: String = "",
    @SerialName("title_en") val titleEn: String = "",
    @SerialName("cover_image_url") val coverImageUrl: String? = null,
    @SerialName("badge_ru") val badgeRu: String? = null,
    @SerialName("badge_en") val badgeEn: String? = null,
    @SerialName("is_published") val isPublished: Boolean = false,
    @SerialName("admin_preview") val adminPreview: Boolean = false,
    @SerialName("starts_at") val startsAt: String? = null,
    @SerialName("ends_at") val endsAt: String? = null,
    @SerialName("sort_order") val sortOrder: Int = 0,
    val slides: List<StorySlideDto> = emptyList()
)

@Serializable
data class AdminStoriesListResponseDto(val stories: List<AdminStoryDto> = emptyList())

@Serializable
data class AdminStoryResponseDto(val story: AdminStoryDto)

@Serializable
data class CreateStoryRequestDto(
    val slug: String,
    @SerialName("title_ru") val titleRu: String,
    @SerialName("title_en") val titleEn: String,
    @SerialName("cover_image_url") val coverImageUrl: String? = null,
    @SerialName("badge_ru") val badgeRu: String? = null,
    @SerialName("badge_en") val badgeEn: String? = null,
    @SerialName("is_published") val isPublished: Boolean = false,
    @SerialName("admin_preview") val adminPreview: Boolean = false,
    @SerialName("starts_at") val startsAt: String? = null,
    @SerialName("ends_at") val endsAt: String? = null,
    @SerialName("sort_order") val sortOrder: Int = 0
)

@Serializable
data class UpdateStoryRequestDto(
    val slug: String? = null,
    @SerialName("title_ru") val titleRu: String? = null,
    @SerialName("title_en") val titleEn: String? = null,
    @SerialName("cover_image_url") val coverImageUrl: String? = null,
    @SerialName("badge_ru") val badgeRu: String? = null,
    @SerialName("badge_en") val badgeEn: String? = null,
    @SerialName("is_published") val isPublished: Boolean? = null,
    @SerialName("admin_preview") val adminPreview: Boolean? = null,
    @SerialName("starts_at") val startsAt: String? = null,
    @SerialName("ends_at") val endsAt: String? = null,
    @SerialName("sort_order") val sortOrder: Int? = null
)

@Serializable
data class StorySlideInputDto(
    @SerialName("slide_order") val slideOrder: Int? = null,
    @SerialName("title_ru") val titleRu: String,
    @SerialName("title_en") val titleEn: String,
    @SerialName("body_ru") val bodyRu: String = "",
    @SerialName("body_en") val bodyEn: String = "",
    @SerialName("media_url") val mediaUrl: String? = null,
    @SerialName("cta_label_ru") val ctaLabelRu: String? = null,
    @SerialName("cta_label_en") val ctaLabelEn: String? = null,
    @SerialName("cta_href") val ctaHref: String? = null,
    @SerialName("accent_token") val accentToken: String? = null
)

@Serializable
data class DeletedStoryResponseDto(val id: String, @SerialName("deleted_at") val deletedAt: String = "")

@Serializable
data class AdminStoryMediaUploadResponseDto(
    val path: String = "",
    val url: String,
    @SerialName("content_type") val contentType: String = "",
    @SerialName("size_bytes") val sizeBytes: Long = 0L
)
