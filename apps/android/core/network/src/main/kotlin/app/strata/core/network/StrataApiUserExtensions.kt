package app.strata.core.network

// --- Security & Sessions ---
suspend fun StrataApiClient.verifyPassword(password: String): VerifyPasswordResponseDto =
    authedPost("/api/v1/security/verify-password", VerifyPasswordRequestDto(password))

suspend fun StrataApiClient.getActiveSessions(): SessionListResponseDto = authedGet("/api/v1/security/sessions")

suspend fun StrataApiClient.revokeSession(sessionId: String): RevokeSessionResponseDto =
    authedDelete("/api/v1/security/sessions/$sessionId")

suspend fun StrataApiClient.revokeOtherSessions(): RevokeOtherSessionsResponseDto =
    authedPost("/api/v1/security/sessions/revoke-others", kotlinx.serialization.json.buildJsonObject {})

suspend fun StrataApiClient.deleteAccount(password: String, totpCode: String?): DeleteAccountResponseDto =
    authedPost("/api/v1/security/delete-account", DeleteAccountRequestDto(password, totpCode))

// --- Export & Restore ---
suspend fun StrataApiClient.downloadExportJson(): ByteArray = authedGetBytes("/api/v1/export/json")

suspend fun StrataApiClient.downloadExportCsv(): ByteArray = authedGetBytes("/api/v1/export/csv")

suspend fun StrataApiClient.importBackupJson(request: ImportBackupRequestDto): ImportBackupResponseDto =
    authedPost("/api/v1/import/json", request)

// --- Stories ---
suspend fun StrataApiClient.getStoriesFeed(): StoriesFeedResponseDto = authedGet("/api/v1/stories")

suspend fun StrataApiClient.markStoryViewed(storyId: String): StoryViewResponseDto =
    authedPost("/api/v1/stories/$storyId/view", kotlinx.serialization.json.buildJsonObject {})
