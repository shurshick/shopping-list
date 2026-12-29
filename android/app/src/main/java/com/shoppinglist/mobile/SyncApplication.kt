package com.shoppinglist.mobile

import android.app.Application
import android.content.Context
import androidx.work.*
import com.shoppinglist.mobile.ui.ShoppingViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

// Both foreground and background sync must use the same queue and mutex.
class SyncApplication : Application() {
    val shopping by lazy { ShoppingViewModel(this) }
}

class QueueWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.Main.immediate) {
        val model = (applicationContext as SyncApplication).shopping
        if (model.sendInBackground()) Result.retry() else Result.success()
    }

    companion object {
        fun schedule(context: Context) {
            val request = OneTimeWorkRequestBuilder<QueueWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setInitialDelay(10, TimeUnit.SECONDS)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork("offline-queue", ExistingWorkPolicy.REPLACE, request)
        }
    }
}
