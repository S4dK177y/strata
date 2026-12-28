package app.strata.core.network

import io.ktor.client.plugins.expectSuccess
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders

suspend fun StrataApiClient.getAdminTelemetry(): AdminTelemetryResponseDto = authedGet("/api/v1/admin/telemetry")

suspend fun StrataApiClient.getAdminInvites(): InviteCodeListResponseDto = authedGet("/api/v1/admin/invites")

suspend fun StrataApiClient.createAdminInvite(req: CreateInviteCodeRequestDto): InviteCodeResponseDto =
    authedPost("/api/v1/admin/invites", req)

suspend fun StrataApiClient.updateAdminInvite(id: String, req: UpdateInviteCodeRequestDto): InviteCodeResponseDto =
    authedPatch("/api/v1/admin/invites/$id", req)

suspend fun StrataApiClient.deleteAdminInvite(id: String): DeletedInviteResponseDto =
    authedDelete("/api/v1/admin/invites/$id")

suspend fun StrataApiClient.getAdminFeatureFlags(): AdminFeatureFlagsResponseDto =
    authedGet("/api/v1/admin/feature-flags")

suspend fun StrataApiClient.updateAdminFeatureFlag(
    key: String,
    req: UpdateFeatureFlagRequestDto
): AdminFeatureFlagResponseDto = authedPatch("/api/v1/admin/feature-flags/$key", req)

suspend fun StrataApiClient.getAdminStories(): AdminStoriesListResponseDto = authedGet("/api/v1/admin/stories")

suspend fun StrataApiClient.createAdminStory(req: CreateStoryRequestDto): AdminStoryResponseDto =
    authedPost("/api/v1/admin/stories", req)

suspend fun StrataApiClient.updateAdminStory(id: String, req: UpdateStoryRequestDto): AdminStoryResponseDto =
    authedPatch("/api/v1/admin/stories/$id", req)

suspend fun StrataApiClient.deleteAdminStory(id: String): DeletedStoryResponseDto =
    authedDelete("/api/v1/admin/stories/$id")

suspend fun StrataApiClient.createAdminStorySlide(storyId: String, req: StorySlideInputDto): AdminStoryResponseDto =
    authedPost("/api/v1/admin/stories/$storyId/slides", req)

suspend fun StrataApiClient.updateAdminStorySlide(
    storyId: String,
    slideId: String,
    req: StorySlideInputDto
): AdminStoryResponseDto = authedPatch("/api/v1/admin/stories/$storyId/slides/$slideId", req)

suspend fun StrataApiClient.deleteAdminStorySlide(storyId: String, slideId: String): AdminStoryResponseDto =
    authedDelete("/api/v1/admin/stories/$storyId/slides/$slideId")

suspend fun StrataApiClient.uploadAdminStoryMedia(
    bytes: ByteArray,
    fileName: String,
    mimeType: String
): AdminStoryMediaUploadResponseDto = executeAuthedWithRetry { token ->
    httpClient.post("${baseUrl()}/api/v1/admin/stories/media") {
        expectSuccess = false
        header(HttpHeaders.Authorization, "Bearer $token")
        setBody(
            MultiPartFormDataContent(
                formData {
                    append(
                        key = "file",
                        value = bytes,
                        headers =
                        Headers.build {
                            append(HttpHeaders.ContentType, mimeType)
                            append(HttpHeaders.ContentDisposition, "filename=\"$fileName\"")
                        }
                    )
                }
            )
        )
    }
}
