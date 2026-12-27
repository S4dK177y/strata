package app.strata.core.data

import android.content.Context
import android.os.Build
import app.strata.core.model.AppReleaseInfo
import app.strata.core.network.GitHubReleasesApi
import app.strata.core.security.Sha256Verifier
import app.strata.core.security.StrataAppBuildInfo
import dagger.hilt.android.qualifiers.ApplicationContext
import io.ktor.client.plugins.ResponseException
import io.ktor.http.HttpStatusCode
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

sealed interface UpdateCheckOutcome {
    data class UpToDate(val currentVersion: String) : UpdateCheckOutcome

    data class UpdateFound(val release: AppReleaseInfo, val matchedAbi: String?) : UpdateCheckOutcome
}

sealed interface DownloadUpdateEvent {
    data class Progress(val percent: Int?) : DownloadUpdateEvent

    data object Verifying : DownloadUpdateEvent

    data class Verified(val apkFile: File) : DownloadUpdateEvent

    data class Failed(val message: String) : DownloadUpdateEvent
}

@Singleton
class AppUpdateRepository
@Inject
constructor(
    @param:ApplicationContext private val context: Context,
    private val releasesApi: GitHubReleasesApi,
    private val buildInfo: StrataAppBuildInfo,
    private val preferencesStore: UpdatePreferencesStore
) {
    suspend fun checkForUpdates(): Result<UpdateCheckOutcome> = try {
        val currentSemVer =
            SemVerParser.parse(buildInfo.versionName)
                ?: error("Invalid current version: ${buildInfo.versionName}")

        val releases = releasesApi.fetchReleases(repo = buildInfo.githubRepo, perPage = 10)
        preferencesStore.markUpdateChecked(System.currentTimeMillis())

        val supportedAbis = Build.SUPPORTED_ABIS?.toList().orEmpty()
        val latest =
            releases
                .asSequence()
                .filter { !it.draft }
                .mapNotNull { dto ->
                    val version = SemVerParser.parse(dto.tagName) ?: return@mapNotNull null
                    dto to version
                }.maxByOrNull { (_, version) -> version }

        if (latest == null || !SemVerParser.isNewer(latest.second, currentSemVer)) {
            Result.success(UpdateCheckOutcome.UpToDate(currentVersion = buildInfo.versionName))
        } else {
            val (dto, version) = latest
            val selected = AbiAssetSelector.selectAssets(dto, supportedAbis)
            val info =
                AppReleaseInfo(
                    tagName = dto.tagName,
                    version = version,
                    releaseNotes = dto.body.orEmpty(),
                    htmlUrl = dto.htmlUrl,
                    publishedAt = dto.publishedAt,
                    apkAsset = selected.apkAsset,
                    checksumsAsset = selected.checksumsAsset
                )
            Result.success(UpdateCheckOutcome.UpdateFound(release = info, matchedAbi = selected.matchedAbi))
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: ResponseException) {
        val friendly =
            when (e.response.status) {
                HttpStatusCode.Forbidden, HttpStatusCode.TooManyRequests ->
                    "GitHub API rate limit reached. Try again later."
                HttpStatusCode.NotFound ->
                    "No releases published yet."
                else -> "GitHub returned HTTP ${e.response.status.value}."
            }
        Result.failure(IllegalStateException(friendly, e))
    } catch (e: IOException) {
        Result.failure(IOException("Network error while checking updates.", e))
    }

    fun downloadAndVerify(release: AppReleaseInfo): Flow<DownloadUpdateEvent> = channelFlow {
        val apkAsset = release.apkAsset
        val checksumsAsset = release.checksumsAsset
        if (apkAsset == null) {
            send(DownloadUpdateEvent.Failed("No compatible APK asset found in release ${release.tagName}"))
            return@channelFlow
        }
        if (checksumsAsset == null) {
            send(DownloadUpdateEvent.Failed("Release ${release.tagName} is missing SHA256SUMS.txt"))
            return@channelFlow
        }

        val updatesDir = prepareUpdatesDir(apkAsset.name)
        val tempFile = File(updatesDir, "${apkAsset.name}.part")
        val targetFile = File(updatesDir, apkAsset.name)

        try {
            send(DownloadUpdateEvent.Progress(0))
            val checksumsText = releasesApi.downloadText(checksumsAsset.downloadUrl)
            val expectedHash =
                Sha256Verifier.findChecksumForAsset(checksumsText, apkAsset.name)
                    ?: error("Checksum entry not found for ${apkAsset.name}")

            releasesApi.downloadFile(apkAsset.downloadUrl, tempFile) { percent ->
                trySend(DownloadUpdateEvent.Progress(percent))
            }

            send(DownloadUpdateEvent.Verifying)
            val verified =
                withContext(Dispatchers.IO) {
                    Sha256Verifier.verifyFile(tempFile, expectedHash)
                }
            if (!verified) {
                tempFile.delete()
                send(DownloadUpdateEvent.Failed("SHA-256 verification failed for ${apkAsset.name}"))
                return@channelFlow
            }
            send(DownloadUpdateEvent.Verified(finalizeApkFile(tempFile, targetFile)))
        } catch (e: CancellationException) {
            tempFile.delete()
            throw e
        } catch (e: ResponseException) {
            tempFile.delete()
            send(DownloadUpdateEvent.Failed(e.message ?: "Server returned an error"))
        } catch (e: IOException) {
            tempFile.delete()
            send(DownloadUpdateEvent.Failed(e.message ?: "Network download failed"))
        } catch (e: IllegalStateException) {
            tempFile.delete()
            send(DownloadUpdateEvent.Failed(e.message ?: "Checksum verification failed"))
        }
    }.flowOn(Dispatchers.IO)

    private fun prepareUpdatesDir(keepApkName: String): File = File(context.cacheDir, "updates").apply {
        mkdirs()
        listFiles()?.forEach { existing ->
            if (existing.name != keepApkName && existing.name.endsWith(".apk")) {
                existing.delete()
            }
        }
    }

    private fun finalizeApkFile(tempFile: File, targetFile: File): File {
        if (targetFile.exists()) targetFile.delete()
        if (!tempFile.renameTo(targetFile)) {
            tempFile.copyTo(targetFile, overwrite = true)
            tempFile.delete()
        }
        return targetFile
    }
}
