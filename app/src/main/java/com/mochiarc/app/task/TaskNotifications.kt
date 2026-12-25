package com.mochiarc.app.task

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.mochiarc.app.MochiArcApp
import com.mochiarc.app.MainActivity
import com.mochiarc.app.R
import com.mochiarc.app.data.TaskStore
import com.mochiarc.engine.TaskRecord
import com.mochiarc.engine.TaskState

/** Builds foreground progress and completion notifications for archive tasks. */
object TaskNotifications {

    fun progress(context: Context, task: TaskRecord, cancelId: String): Notification {
        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_TAB, MainActivity.TAB_TASKS)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val cancel = PendingIntent.getBroadcast(
            context, cancelId.hashCode(),
            Intent(context, CancelTaskReceiver::class.java).apply {
                action = CancelTaskReceiver.ACTION_CANCEL
                putExtra(CancelTaskReceiver.EXTRA_TASK_ID, cancelId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val pct = task.progress
        return NotificationCompat.Builder(context, MochiArcApp.CHANNEL_TASKS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.notif_running))
            .setContentText(task.sourceLabel)
            .setContentIntent(open)
            .addAction(R.drawable.ic_notification, context.getString(R.string.notif_cancel), cancel)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .apply {
                if (pct in 0..100) setProgress(100, pct, false) else setProgress(0, 0, true)
            }
            .build()
    }

    fun result(context: Context, task: TaskRecord, store: TaskStore): Notification {
        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_TAB, MainActivity.TAB_TASKS)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val ok = task.state == TaskState.DONE
        val title = when (task.state) {
            TaskState.DONE -> context.getString(R.string.notif_done)
            TaskState.CANCELLED -> context.getString(R.string.notif_cancel)
            else -> context.getString(R.string.notif_failed)
        }
        val body = if (ok) task.sourceLabel else task.error ?: task.sourceLabel
        return NotificationCompat.Builder(context, MochiArcApp.CHANNEL_RESULTS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .build()
    }
}
