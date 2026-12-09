package com.example.nanolink.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.nanolink.NanoLinkApplication
import java.io.IOException

class AlarmReconcileWorker(context: Context, parameters: WorkerParameters) :
    CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val sync = (applicationContext as NanoLinkApplication).alarmSync
        return try {
            sync.reconcile()
            Result.success()
        } catch (_: IOException) {
            Result.retry()
        }
    }
}
