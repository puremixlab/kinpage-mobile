package com.puremixlab.kinpage.android

import android.app.Application
import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

internal class KinpageApp : Application() {
    val store by lazy { LocalStore(this) }
    val vault by lazy { DeviceVault(this) }
    val desktop = DesktopClient()
    val feeds = FeedReader()
    private val dispatch = Mutex()

    fun schedule(draftId: String) {
        val work = OneTimeWorkRequestBuilder<DeliveryWorker>()
            .setInputData(workDataOf("draft" to draftId))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(this).enqueueUniqueWork("publish-$draftId", ExistingWorkPolicy.KEEP, work)
    }

    suspend fun deliver(draftId: String, updateAccepted: Boolean) = dispatch.withLock {
        withContext(Dispatchers.IO) {
            val local = store.publication(draftId) ?: return@withContext
            if (local.blocked != null || local.task?.status?.finished == true ||
                (!updateAccepted && local.task != null)
            ) return@withContext
            val connection = vault.devices().list.find { it.identity == local.identity }
                ?: throw KinpageError(Issue.Authentication)
            if (connection is DesktopConnection.Relay && connection.desktopId != local.desktopId) {
                throw KinpageError(Issue.WrongDesktop)
            }
            val cached = store.workspace(connection.identity)
            if (cached != null && cached.desktopId != local.desktopId) throw KinpageError(Issue.WrongDesktop)
            try {
                val task = if (local.task == null) desktop.submit(connection, local)
                    else desktop.task(connection, local.desktopId, local.task.id)
                store.rememberPublication(local, task)
            } catch (error: KinpageError) {
                if (local.task == null && error.issue in terminalAdmissionIssues) {
                    store.blockPublication(local.operationId, error.issue)
                }
                throw error
            }
        }
    }

    private companion object {
        val terminalAdmissionIssues = setOf(Issue.Conflict, Issue.Publication, Issue.Site)
    }
}

class DeliveryWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val id = inputData.getString("draft") ?: return Result.failure()
        return try {
            (applicationContext as KinpageApp).deliver(id, updateAccepted = false)
            Result.success()
        } catch (error: KinpageError) {
            when (error.issue) {
                Issue.Offline, Issue.Timeout, Issue.Response -> Result.retry()
                else -> Result.failure()
            }
        }
    }
}
