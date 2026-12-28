package app.strata.finance

import android.content.Context
import app.strata.core.data.WidgetRefreshTrigger
import app.strata.core.security.StrataAppBuildInfo
import app.strata.core.security.UserAgentProvider
import app.strata.feature.widgets.StrataWidgetUpdater
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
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
        defaultApiBaseUrl = BuildConfig.STRATA_API_BASE_URL,
        supabaseUrl = BuildConfig.SUPABASE_URL,
        supabaseAnonKey = BuildConfig.SUPABASE_ANON_KEY
    )

    @Provides
    @Singleton
    fun provideUserAgentProvider(buildInfo: StrataAppBuildInfo): UserAgentProvider = UserAgentProvider(buildInfo)

    @Provides
    @Singleton
    fun provideWidgetRefreshTrigger(@ApplicationContext context: Context): WidgetRefreshTrigger = WidgetRefreshTrigger {
        StrataWidgetUpdater.refreshAll(context)
    }
}
