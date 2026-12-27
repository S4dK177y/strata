package app.strata.finance

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import app.strata.core.data.DeltaSyncWorker
import app.strata.core.data.UpdateCheckWorker
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class StrataApplication :
    Application(),
    Configuration.Provider {
    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    override val workManagerConfiguration: Configuration
        get() =
            Configuration
                .Builder()
                .setWorkerFactory(workerFactory)
                .build()

    override fun onCreate() {
        super.onCreate()
        UpdateCheckWorker.ensureChannel(this)
        UpdateCheckWorker.schedulePeriodic(this)
        DeltaSyncWorker.schedulePeriodic(this)
    }
}
