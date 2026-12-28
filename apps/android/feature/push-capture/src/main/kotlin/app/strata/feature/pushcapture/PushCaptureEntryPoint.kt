package app.strata.feature.pushcapture

import app.strata.core.data.FinanceLocalRepository
import app.strata.core.data.UpdatePreferencesStore
import app.strata.core.data.WidgetRefreshTrigger
import app.strata.core.database.StrataDatabase
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@EntryPoint
@InstallIn(SingletonComponent::class)
interface PushCaptureEntryPoint {
    fun processor(): PushCaptureProcessor

    fun financeRepository(): FinanceLocalRepository

    fun database(): StrataDatabase

    fun preferencesStore(): UpdatePreferencesStore

    fun pushPreferencesStore(): PushCapturePreferencesStore

    fun inspectorBuffer(): PushInspectorBuffer

    fun notifier(): PushCaptureNotifier

    fun widgetRefreshTrigger(): WidgetRefreshTrigger
}
