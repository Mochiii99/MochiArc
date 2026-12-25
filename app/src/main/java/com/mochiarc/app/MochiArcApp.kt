package com.mochiarc.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.work.Configuration
import com.mochiarc.app.data.Prefs
import com.mochiarc.app.data.TaskStore
import com.mochiarc.engine.ArchiveEngine
import com.mochiarc.engine.SevenZBackend
import java.io.File

/**
 * Application entry point: initializes preferences, task store, notification
 * channels, WorkManager, and unpacks the bundled 7zz binary into private storage.
 */
class MochiArcApp : Application(), Configuration.Provider {

    companion object {
        lateinit var instance: MochiArcApp
            private set

        const val CHANNEL_TASKS = "mochiarc_tasks"
        const val CHANNEL_RESULTS = "mochiarc_results"
    }

    lateinit var prefs: Prefs
        private set
    lateinit var taskStore: TaskStore
        private set

    /** Null when the 7zz asset is absent (e.g. debug build without native job). */
    var sevenZBinary: File? = null
        private set

    val engine: ArchiveEngine
        get() = ArchiveEngine(
            sevenZ = sevenZBinary?.let { SevenZBackend(it) },
            workDir = File(filesDir, "work"),
        )

    override fun onCreate() {
        super.onCreate()
        instance = this
        prefs = Prefs(this)
        taskStore = TaskStore(this)
        sevenZBinary = unpackSevenZ()
        createNotificationChannels()
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setMinimumLoggingLevel(android.util.Log.INFO)
            .build()

    private fun unpackSevenZ(): File? {
        val target = File(filesDir, "bin/7zz_arm64")
        return try {
            if (!target.exists() || target.length() == 0L || !target.canExecute()) {
                target.parentFile?.mkdirs()
                assets.open("7zz/7zz_arm64").use { ins ->
                    target.outputStream().use { out -> ins.copyTo(out) }
                }
            }
            if (target.setExecutable(true, false)) target else null
        } catch (_: Exception) {
            // Asset is produced by CI only; without it ZIP and TAR still work.
            null
        }
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val tasks = NotificationChannel(
            CHANNEL_TASKS,
            getString(R.string.notif_channel_tasks),
            NotificationManager.IMPORTANCE_LOW,
        ).apply { setShowBadge(false) }
        val results = NotificationChannel(
            CHANNEL_RESULTS,
            getString(R.string.notif_channel_results),
            NotificationManager.IMPORTANCE_DEFAULT,
        )
        nm.createNotificationChannel(tasks)
        nm.createNotificationChannel(results)
    }
}
