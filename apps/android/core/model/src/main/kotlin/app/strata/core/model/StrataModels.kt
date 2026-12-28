package app.strata.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class ThemeMode(val wireName: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark")
    ;

    companion object {
        fun fromWireName(value: String?): ThemeMode = entries.firstOrNull { it.wireName == value } ?: SYSTEM
    }
}

@Serializable
enum class AccentPalette(val wireName: String) {
    EMERALD("emerald"),
    OCEAN("ocean"),
    AMETHYST("amethyst"),
    SUNSET("sunset"),
    GRAPHITE("graphite")
    ;

    companion object {
        fun fromWireName(value: String?): AccentPalette = entries.firstOrNull { it.wireName == value } ?: EMERALD
    }
}

@Serializable
enum class AppLocale(val wireName: String) {
    RU("ru"),
    EN("en")
    ;

    companion object {
        fun fromWireName(value: String?): AppLocale =
            entries.firstOrNull { value?.startsWith(it.wireName, ignoreCase = true) == true } ?: RU
    }
}

@Serializable
data class SemVer(val major: Int, val minor: Int, val patch: Int) : Comparable<SemVer> {
    override fun compareTo(other: SemVer): Int =
        compareValuesBy(this, other, SemVer::major, SemVer::minor, SemVer::patch)

    override fun toString(): String = "$major.$minor.$patch"
}

@Serializable
data class ReleaseAsset(val name: String, val downloadUrl: String, val sizeBytes: Long)

@Serializable
data class AppReleaseInfo(
    val tagName: String,
    val version: SemVer,
    val releaseNotes: String,
    val htmlUrl: String,
    val publishedAt: String?,
    val apkAsset: ReleaseAsset?,
    val checksumsAsset: ReleaseAsset?
)

sealed interface UpdateCheckState {
    data object Idle : UpdateCheckState

    data object Checking : UpdateCheckState

    data class UpToDate(val currentVersion: String) : UpdateCheckState

    data class UpdateAvailable(val release: AppReleaseInfo, val matchedAbi: String?) : UpdateCheckState

    data class Downloading(val release: AppReleaseInfo, val progressPercent: Int?) : UpdateCheckState

    data class Verifying(val release: AppReleaseInfo) : UpdateCheckState

    data class ReadyToInstall(val release: AppReleaseInfo, val apkPath: String) : UpdateCheckState

    data class Error(val message: String) : UpdateCheckState
}

data class QuickAddPreset(
    val typeWireName: String? = null,
    val amountMinor: Long? = null,
    val accountFromId: String? = null,
    val accountToId: String? = null,
    val categoryId: String? = null,
    val goalId: String? = null,
    val debtId: String? = null,
    val recurringPaymentId: String? = null,
    val comment: String? = null,
    val isDraft: Boolean = false
)
