package app.strata.feature.widgets

import android.content.Context
import android.content.Intent
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.updateAll
import dagger.hilt.android.EntryPointAccessors

object StrataWidgetIntents {
    const val ACTION_QUICK_ADD = "app.strata.finance.action.QUICK_ADD_OVERLAY"
    const val EXTRA_PRESET_TYPE = "extra_preset_type"
    const val ACTION_OPEN_DRAFTS = "app.strata.finance.action.OPEN_DRAFTS"

    fun quickAddIntent(context: Context, typeWireName: String): Intent = Intent(ACTION_QUICK_ADD).apply {
        setPackage(context.packageName)
        putExtra(EXTRA_PRESET_TYPE, typeWireName)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }

    fun openDraftsIntent(context: Context): Intent = Intent(ACTION_OPEN_DRAFTS).apply {
        setPackage(context.packageName)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }

    fun openAppIntent(context: Context): Intent = context.packageManager
        .getLaunchIntentForPackage(context.packageName)
        ?.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP) }
        ?: openDraftsIntent(context)
}

class ToggleWidgetPrivacyAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val entryPoint = EntryPointAccessors.fromApplication(context.applicationContext, WidgetEntryPoint::class.java)
        val store = entryPoint.preferencesStore()
        val current = store.snapshot().privacyBlur
        store.setPrivacyBlur(!current)
        StrataWidgetUpdater.refreshAll(context)
    }
}

object StrataWidgetUpdater {
    suspend fun refreshAll(context: Context) {
        runCatching { StrataCompactWidget().updateAll(context.applicationContext) }
        runCatching { StrataDashboardWidget().updateAll(context.applicationContext) }
    }
}
