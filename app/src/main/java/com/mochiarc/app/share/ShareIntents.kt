package com.mochiarc.app.share

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

/** Builds share intents with a FileProvider URI (no file:// exposure). */
object ShareIntents {

    fun shareFiles(context: Context, files: List<File>, choiceTitle: String): Intent {
        val uris = files.filter { it.exists() }.map { fileUri(context, it) }
        val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "*/*"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(intent, choiceTitle)
    }

    fun shareFile(context: Context, file: File, choiceTitle: String): Intent =
        shareFiles(context, listOf(file), choiceTitle)

    fun viewFile(context: Context, file: File, mime: String = "*/*"): Intent =
        Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(fileUri(context, file), mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    fun fileUri(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
}
