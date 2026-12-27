package app.strata.finance

import app.strata.core.security.StrataAppBuildInfo
import app.strata.core.security.UserAgentProvider
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides
    @Singleton
    fun provideBuildInfo(): StrataAppBuildInfo = StrataAppBuildInfo(
        versionName = BuildConfig.VERSION_NAME,
        versionCode = BuildConfig.VERSION_CODE,
        githubRepo = BuildConfig.GITHUB_REPO,
        defaultApiBaseUrl = BuildConfig.STRATA_API_BASE_URL
    )

    @Provides
    @Singleton
    fun provideUserAgentProvider(buildInfo: StrataAppBuildInfo): UserAgentProvider = UserAgentProvider(buildInfo)
}
