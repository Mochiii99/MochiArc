package com.mochiarc.app.task

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.WorkManager
import com.mochiarc.app.MochiArcApp
import com.mochiarc.app.R
import com.mochiarc.engine.TaskState

/** Cancels a WorkManager task and marks the stored record cancelled. */
class CancelTaskReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra(EXTRA_TASK_ID) ?: return
        WorkManager.getInstance(context).cancelUniqueWork(id)
        val app = context.applicationContext as? MochiArcApp ?: return
        app.taskStore.update(id) {
            it.copy(
                state = TaskState.CANCELLED,
                detail = context.getString(R.string.notif_cancel),
                finishedAt = System.currentTimeMillis(),
            )
        }
    }

    companion object {
        const val ACTION_CANCEL = "com.mochiarc.app.CANCEL_TASK"
        const val EXTRA_TASK_ID = "task_id"
    }
}
