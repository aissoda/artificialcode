package com.waktu.app.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.waktu.app.WaktuApplication
import com.waktu.app.data.timetable.RefreshResult

class RefreshWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as WaktuApplication).container
        val zone = container.selectedZoneStore.current()
        val result = try {
            container.timetableRepository.refresh(zone.code, force = false)
        } finally {
            try {
                container.alarmCoordinator.syncNow()
            } catch (_: Exception) {
                // Refresh status is reported independently; the coordinator retries on next trigger.
            }
        }
        return when (result) {
            is RefreshResult.Success, is RefreshResult.Skipped -> Result.success()
            is RefreshResult.Failure, is RefreshResult.Partial ->
                if (runAttemptCount + 1 < MAX_ATTEMPTS) {
                    Result.retry()
                } else {
                    Result.failure()
                }
        }
    }

    companion object {
        const val MAX_ATTEMPTS = 3
        const val TAG = "timetable-refresh"
    }
}
