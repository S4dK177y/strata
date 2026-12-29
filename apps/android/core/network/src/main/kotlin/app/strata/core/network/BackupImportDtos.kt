package app.strata.core.network

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@Serializable
data class ImportBackupRequestDto(
    val backup: JsonObject,
    @SerialName("conflict_strategy") val conflictStrategy: String,
    @SerialName("restore_profile") val restoreProfile: Boolean,
    @SerialName("dry_run") val dryRun: Boolean
)

@Serializable
data class BackupEntitySummaryDto(
    @SerialName("in_backup") val inBackup: Int = 0,
    @SerialName("to_create") val toCreate: Int = 0,
    @SerialName("to_update") val toUpdate: Int = 0,
    val unchanged: Int = 0,
    @SerialName("conflicts_skipped") val conflictsSkipped: Int = 0,
    @SerialName("duplicates_skipped") val duplicatesSkipped: Int = 0
)

@Serializable
data class BackupSummaryTotalsDto(
    @SerialName("total_in_backup") val totalInBackup: Int = 0,
    @SerialName("to_create") val toCreate: Int = 0,
    @SerialName("to_update") val toUpdate: Int = 0,
    val unchanged: Int = 0,
    @SerialName("conflicts_skipped") val conflictsSkipped: Int = 0,
    @SerialName("duplicates_skipped") val duplicatesSkipped: Int = 0,
    @SerialName("profile_will_update") val profileWillUpdate: Boolean = false
)

@Serializable
data class ImportBackupResponseDto(
    @SerialName("dry_run") val dryRun: Boolean = true,
    @SerialName("conflict_strategy") val conflictStrategy: String = "skip_existing",
    @SerialName("schema_version") val schemaVersion: String = "1.0",
    @SerialName("exported_at") val exportedAt: String = "",
    @SerialName("can_apply") val canApply: Boolean = false,
    val applied: Boolean = false,
    val summary: BackupSummaryTotalsDto = BackupSummaryTotalsDto(),
    val entities: Map<String, BackupEntitySummaryDto> = emptyMap(),
    val warnings: List<String> = emptyList(),
    val errors: List<String> = emptyList()
)
