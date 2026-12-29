package com.example.garden.repository.downloads

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.ServiceInfo
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.garden.App
import com.example.garden.R
import com.example.garden.database.entities.DownloadEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.seconds

private const val WORK_NAME = "downloads"
private const val CHANNEL_ID = "downloads"
private const val NOTIFICATION_ID = 2001

/**
 * Скачивает очередь из таблицы downloads по одной загрузке. Сама очередь лежит в БД, поэтому, если Android остановит
 * работу или пропадёт сеть, WorkManager запустит её снова, и она продолжится с того же места.
 */
class DownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    private val repository = (applicationContext as App).downloadRepository

    override suspend fun doWork(): Result {
        repository.restoreInterrupted()
        while (true) {
            val download = repository.getNext() ?: return Result.success()
            if (processWithNotification(download) == DownloadResult.NoNetwork) return Result.retry()
        }
    }

    @OptIn(FlowPreview::class)
    private suspend fun processWithNotification(download: DownloadEntity): DownloadResult = coroutineScope {
        showNotification(download, progress = null)
        val updates = launch {
            repository.progress
                .map { it[download.id] }
                .sample(1.seconds)
                .map { progress -> progress?.let { (it.fraction * 100).roundToInt() } }
                .distinctUntilChanged()
                .collect { showNotification(download, it) }
        }
        repository.process(download).also { updates.cancel() }
    }

    /** С уведомлением система не останавливает работу через 10 минут. Из фона показать его может не дать: тогда качаем без него. */
    private suspend fun showNotification(download: DownloadEntity, progress: Int?) {
        try {
            setForeground(createForegroundInfo(download.title, progress))
        } catch (e: CancellationException) {
            throw e
        } catch (e: IllegalStateException) {
            Log.w(DOWNLOADS_LOG_TAG, "Уведомление не показано: ${e.message}")
        }
    }

    override suspend fun getForegroundInfo(): ForegroundInfo =
        createForegroundInfo(applicationContext.getString(R.string.downloadsTitle), progress = null)

    private fun createForegroundInfo(title: String, progress: Int?): ForegroundInfo {
        applicationContext.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                applicationContext.getString(R.string.downloadsTitle),
                NotificationManager.IMPORTANCE_LOW
            )
        )
        return ForegroundInfo(
            NOTIFICATION_ID,
            createNotification(title, progress),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        )
    }

    private fun createNotification(title: String, progress: Int?): Notification {
        val openApp = PendingIntent.getActivity(
            applicationContext, 0,
            applicationContext.packageManager.getLaunchIntentForPackage(applicationContext.packageName),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(applicationContext.getString(R.string.downloading))
            .setContentText(title)
            .setProgress(100, progress ?: 0, progress == null)
            .setContentIntent(openApp)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .build()
    }

    companion object {
        /** Если работа уже идёт, новая встанет за ней: так не потеряется загрузка, добавленная в последний момент */
        fun start(context: Context) {
            val request = OneTimeWorkRequestBuilder<DownloadWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        }
    }
}
