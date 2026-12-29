package app.strata.core.data

import app.strata.core.network.ImportBackupRequestDto
import app.strata.core.network.ImportBackupResponseDto
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupImportParsingTest {
    private val json =
        Json {
            ignoreUnknownKeys = true
            isLenient = true
            explicitNulls = false
        }

    @Test
    fun acceptsValidStrataV1JsonObject() {
        val raw = """{"schema_version":"1.0","exported_at":"2026-12-29T10:00:00.000Z","accounts":[]}"""
        val obj = parseAndValidateStrataBackupV1(raw, json)
        val req =
            ImportBackupRequestDto(
                backup = obj,
                conflictStrategy = "prefer_newer",
                restoreProfile = false,
                dryRun = true
            )
        val encoded = json.encodeToString(req)
        val decoded = json.parseToJsonElement(encoded).jsonObject
        assertEquals("prefer_newer", decoded["conflict_strategy"]?.jsonPrimitive?.content)
        assertEquals("true", decoded["dry_run"]?.jsonPrimitive?.content)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsWrongSchemaVersion() {
        parseAndValidateStrataBackupV1("""{"schema_version":"2.0"}""", json)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsCsvText() {
        parseAndValidateStrataBackupV1("id,amount,category\n1,100,Food", json)
    }

    @Test
    fun decodesPreviewResponseAccurately() {
        val raw =
            """
            {
              "dry_run": true,
              "conflict_strategy": "skip_existing",
              "schema_version": "1.0",
              "exported_at": "2026-12-29T10:00:00.000Z",
              "can_apply": true,
              "applied": false,
              "summary": {
                "total_in_backup": 5,
                "to_create": 3,
                "to_update": 1,
                "unchanged": 1,
                "conflicts_skipped": 0,
                "duplicates_skipped": 0,
                "profile_will_update": false
              },
              "entities": {
                "accounts": {
                  "in_backup": 1,
                  "to_create": 1,
                  "to_update": 0,
                  "unchanged": 0,
                  "conflicts_skipped": 0,
                  "duplicates_skipped": 0
                }
              },
              "warnings": ["minor warning"],
              "errors": []
            }
            """.trimIndent()
        val parsed = json.decodeFromString<ImportBackupResponseDto>(raw)
        assertTrue(parsed.canApply)
        assertEquals(3, parsed.summary.toCreate)
        assertEquals(1, parsed.entities["accounts"]?.toCreate)
        assertEquals(listOf("minor warning"), parsed.warnings)
    }
}
