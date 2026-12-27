package app.strata.core.data

import app.strata.core.model.SemVer
import app.strata.core.network.GitHubReleaseAssetDto
import app.strata.core.network.GitHubReleaseDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateParsingTest {
    @Test
    fun parsesValidSemVerTagsAndRejectsInvalid() {
        assertEquals(SemVer(0, 10, 0), SemVerParser.parse("v0.10.0"))
        assertEquals(SemVer(1, 2, 3), SemVerParser.parse("1.2.3"))
        assertNull(SemVerParser.parse("v1.0.0-alpha.1"))
        assertNull(SemVerParser.parse("invalid"))
        assertTrue(SemVerParser.isNewer(SemVer(0, 11, 0), SemVer(0, 10, 0)))
        assertTrue(SemVerParser.isNewer(SemVer(1, 0, 0), SemVer(0, 15, 9)))
        assertFalse(SemVerParser.isNewer(SemVer(0, 10, 0), SemVer(0, 10, 0)))
    }

    @Test
    fun selectsExactAbiApkAndChecksumsWithUniversalFallback() {
        val release =
            GitHubReleaseDto(
                tagName = "v0.11.0",
                assets =
                listOf(
                    GitHubReleaseAssetDto("strata-v0.11.0-arm64-v8a.apk", "https://example/arm64", 100),
                    GitHubReleaseAssetDto("strata-v0.11.0-x86_64.apk", "https://example/x86_64", 110),
                    GitHubReleaseAssetDto("strata-v0.11.0-universal.apk", "https://example/uni", 150),
                    GitHubReleaseAssetDto("SHA256SUMS.txt", "https://example/sums", 1)
                )
            )

        val armResult = AbiAssetSelector.selectAssets(release, listOf("arm64-v8a", "armeabi-v7a"))
        assertEquals("arm64-v8a", armResult.matchedAbi)
        assertEquals("strata-v0.11.0-arm64-v8a.apk", armResult.apkAsset?.name)
        assertEquals("SHA256SUMS.txt", armResult.checksumsAsset?.name)

        val fallback = AbiAssetSelector.selectAssets(release, listOf("armeabi-v7a"))
        assertEquals("universal", fallback.matchedAbi)
        assertEquals("strata-v0.11.0-universal.apk", fallback.apkAsset?.name)
    }
}
