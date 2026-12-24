package com.sanobld.suite.update

import android.app.job.JobParameters
import android.app.job.JobService
import com.sanobld.suite.SuiteContainer
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Once a day, when there is a network: is there a new version? Application.onCreate ran before. */
class UpdateJob : JobService() {
    private var work: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val container = SuiteContainer.instanceOrNull ?: return false
        work = container.appScope.launch {
            try {
                Updater.checkInBackground()
            } finally {
                jobFinished(params, false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        work?.cancel()
        return false
    }
}
