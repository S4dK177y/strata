package app.strata.core.data

import app.strata.core.model.ReleaseAsset
import app.strata.core.model.SemVer
import app.strata.core.network.GitHubReleaseDto

object SemVerParser {
    private val TAG_PATTERN = Regex("^v?(\\d+)\\.(\\d+)\\.(\\d+)$")

    fun parse(raw: String): SemVer? {
        val match = TAG_PATTERN.matchEntire(raw.trim()) ?: return null
        val major = match.groupValues[1].toIntOrNull() ?: return null
        val minor = match.groupValues[2].toIntOrNull() ?: return null
        val patch = match.groupValues[3].toIntOrNull() ?: return null
        return SemVer(major = major, minor = minor, patch = patch)
    }

    fun isNewer(candidate: SemVer, current: SemVer): Boolean = candidate > current
}

object AbiAssetSelector {
    data class SelectionResult(val apkAsset: ReleaseAsset?, val matchedAbi: String?, val checksumsAsset: ReleaseAsset?)

    fun selectAssets(release: GitHubReleaseDto, supportedAbis: List<String>): SelectionResult {
        val assets =
            release.assets.map { dto ->
                ReleaseAsset(
                    name = dto.name,
                    downloadUrl = dto.browserDownloadUrl,
                    sizeBytes = dto.size
                )
            }
        val checksumsAsset = assets.firstOrNull { it.name.equals("SHA256SUMS.txt", ignoreCase = true) }
        val apkAssets = assets.filter { it.name.endsWith(".apk", ignoreCase = true) }

        for (abi in supportedAbis) {
            val match = apkAssets.firstOrNull { it.name.contains("-$abi.apk", ignoreCase = true) }
            if (match != null) {
                return SelectionResult(apkAsset = match, matchedAbi = abi, checksumsAsset = checksumsAsset)
            }
        }

        val universal = apkAssets.firstOrNull { it.name.contains("-universal.apk", ignoreCase = true) }
        if (universal != null) {
            return SelectionResult(apkAsset = universal, matchedAbi = "universal", checksumsAsset = checksumsAsset)
        }

        return SelectionResult(
            apkAsset = apkAssets.firstOrNull(),
            matchedAbi = null,
            checksumsAsset = checksumsAsset
        )
    }
}
