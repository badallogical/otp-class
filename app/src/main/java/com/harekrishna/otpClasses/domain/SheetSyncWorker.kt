package com.harekrishna.otpClasses.domain

import android.content.Context
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.harekrishna.otpClasses.data.sources.repos.StudentRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit
import kotlin.coroutines.cancellation.CancellationException

@HiltWorker
class SheetSyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val studentRepository: StudentRepository
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val phone = inputData.getString(KEY_PHONE) ?: return@withContext Result.failure()
        val updated = inputData.getBoolean(KEY_UPDATED, false)

        try {
            // Read the latest data from Room
            val student = studentRepository.getStudentDTOByPhone(phone)
                ?: return@withContext Result.failure()

            studentRepository.syncStudent(student, updated)
            studentRepository.updateStudentToSynced(phone)
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("SheetSync", "Sheet sync failed, will retry", e)
            Result.retry()
        }
    }

    companion object {
        private const val KEY_PHONE = "phone"
        private const val KEY_UPDATED = "updated"

        fun enqueue(context: Context, phone: String, updated: Boolean) {
            val request = OneTimeWorkRequestBuilder<SheetSyncWorker>()
                .setInputData(workDataOf(KEY_PHONE to phone, KEY_UPDATED to updated))
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()

            WorkManager.getInstance(context).enqueueUniqueWork(
                "sheet_sync_$phone",
                ExistingWorkPolicy.APPEND_OR_REPLACE,
                request
            )
        }
    }
}