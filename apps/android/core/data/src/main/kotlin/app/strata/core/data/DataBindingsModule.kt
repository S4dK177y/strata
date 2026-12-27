package app.strata.core.data

import app.strata.core.network.ServerBaseUrlProvider
import app.strata.core.security.StrataAppBuildInfo
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DataBindingsModule {
    @Provides
    @Singleton
    fun provideServerBaseUrlProvider(
        preferencesStore: UpdatePreferencesStore,
        buildInfo: StrataAppBuildInfo
    ): ServerBaseUrlProvider = ServerBaseUrlProvider {
        val custom = preferencesStore.snapshot().customServerUrl.trim()
        custom.ifBlank { buildInfo.defaultApiBaseUrl }
    }
}
