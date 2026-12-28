package app.strata.core.data

fun interface WidgetRefreshTrigger {
    suspend fun refreshAll()
}
