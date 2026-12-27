package app.strata.core.network

import app.strata.core.security.UserAgentProvider
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.DefaultRequest
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.contentLength
import io.ktor.serialization.kotlinx.json.json
import io.ktor.utils.io.readAvailable
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class GitHubReleaseDto(
    @SerialName("tag_name") val tagName: String,
    @SerialName("draft") val draft: Boolean = false,
    @SerialName("prerelease") val prerelease: Boolean = false,
    @SerialName("body") val body: String? = null,
    @SerialName("html_url") val htmlUrl: String = "",
    @SerialName("published_at") val publishedAt: String? = null,
    @SerialName("assets") val assets: List<GitHubReleaseAssetDto> = emptyList()
)

@Serializable
data class GitHubReleaseAssetDto(
    @SerialName("name") val name: String,
    @SerialName("browser_download_url") val browserDownloadUrl: String,
    @SerialName("size") val size: Long = 0L
)

class GitHubReleasesApi
@Inject
constructor(private val httpClient: HttpClient) {
    suspend fun fetchReleases(repo: String, perPage: Int = 10): List<GitHubReleaseDto> = httpClient
        .get("https://api.github.com/repos/$repo/releases?per_page=$perPage") {
            header(HttpHeaders.Accept, "application/vnd.github+json")
        }.body()

    suspend fun downloadText(url: String): String = httpClient.get(url).body()

    suspend fun downloadFile(url: String, destination: File, onProgress: (percent: Int?) -> Unit) {
        destination.parentFile?.mkdirs()
        httpClient.prepareGet(url).execute { response ->
            val totalBytes = response.contentLength()?.takeIf { it > 0L }
            val channel = response.bodyAsChannel()
            val buffer = ByteArray(DOWNLOAD_BUFFER_SIZE)
            var downloaded = 0L
            var lastReported = -1
            destination.outputStream().use { out ->
                while (!channel.isClosedForRead) {
                    val read = channel.readAvailable(buffer, 0, buffer.size)
                    if (read <= 0) break
                    out.write(buffer, 0, read)
                    downloaded += read
                    val percent =
                        totalBytes?.let { ((downloaded * 100L) / it).toInt().coerceIn(0, 100) }
                    if (percent == null || percent != lastReported) {
                        lastReported = percent ?: -1
                        onProgress(percent)
                    }
                }
            }
        }
    }

    private companion object {
        const val DOWNLOAD_BUFFER_SIZE = 16 * 1024
    }
}

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {
    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
        coerceInputValues = true
    }

    @Provides
    @Singleton
    fun provideHttpClient(json: Json, userAgentProvider: UserAgentProvider): HttpClient = HttpClient(OkHttp) {
        expectSuccess = true
        install(ContentNegotiation) {
            json(json)
        }
        install(DefaultRequest) {
            header(HttpHeaders.UserAgent, userAgentProvider.headerValue())
        }
    }
}
