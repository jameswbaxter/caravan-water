package caravan.water.meter

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit

class MeterWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        when (inputData.getString(KEY_ACTION)) {
            ACTION_RESET -> MeterRepository.reset(applicationContext)
            else -> MeterRepository.refresh(applicationContext)
        }
        // Failures are recorded in MeterStore and shown on the widget; the hourly job just tries again
        // next hour. A failed reset is never retried behind the user's back.
        return Result.success()
    }

    companion object {
        const val KEY_ACTION = "action"
        const val ACTION_REFRESH = "refresh"
        const val ACTION_RESET = "reset"
    }
}

object MeterWork {
    private const val HOURLY = "hourly-refresh"
    private const val NOW = "refresh-now"
    private const val RESET = "reset"

    fun scheduleHourly(context: Context) {
        val request = PeriodicWorkRequestBuilder<MeterWorker>(1, TimeUnit.HOURS)
            .setInputData(workDataOf(MeterWorker.KEY_ACTION to MeterWorker.ACTION_REFRESH))
            .build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(HOURLY, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun refreshNow(context: Context) = oneOff(context, NOW, MeterWorker.ACTION_REFRESH, ExistingWorkPolicy.KEEP)

    fun resetNow(context: Context) = oneOff(context, RESET, MeterWorker.ACTION_RESET, ExistingWorkPolicy.REPLACE)

    private fun oneOff(context: Context, name: String, action: String, policy: ExistingWorkPolicy) {
        val request = OneTimeWorkRequestBuilder<MeterWorker>()
            .setInputData(workDataOf(MeterWorker.KEY_ACTION to action))
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(name, policy, request)
    }
}
