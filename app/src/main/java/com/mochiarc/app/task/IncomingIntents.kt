package com.mochiarc.app.task

import android.net.Uri

/** Incoming share/launch intents parsed into actions for MainActivity. */
sealed interface IncomingAction {
    data class Inspect(val uri: Uri, val displayName: String) : IncomingAction
    data class CreateFromShare(val uris: List<Uri>, val names: List<String>) : IncomingAction
    data class ExtractHere(val uri: Uri, val displayName: String, val folderUri: Uri?) : IncomingAction
}

/** Extracts intent extras and display names without holding onto the Intent. */
object IncomingIntents {

    fun parse(intent: android.content.Intent): IncomingAction? {
        val action = intent.action ?: return null
        val clip = intent.clipData
        val single: Uri? = intent.data ?: if (clip != null && clip.itemCount > 0) clip.getItemAt(0).uri else null
        val extras = intent.getParcelableArrayListExtra<Uri>(android.content.Intent.EXTRA_STREAM)

        return when (action) {
            android.content.Intent.ACTION_SEND,
            android.content.Intent.ACTION_SEND_MULTIPLE -> {
                val uris = (extras ?: emptyList()) + listOfNotNull(single)
                if (uris.isEmpty()) null
                else IncomingAction.CreateFromShare(uris.distinct(), uris.map { nameOf(it) })
            }
            android.content.Intent.ACTION_VIEW -> {
                val uri = single ?: return null
                val here = intent.getBooleanExtra(EXTRA_EXTRACT_HERE, false)
                val folder = intent.getStringExtra(EXTRA_FOLDER_URI)?.let { runCatching { Uri.parse(it) }.getOrNull() }
                if (here) IncomingAction.ExtractHere(uri, nameOf(uri), folder)
                else IncomingAction.Inspect(uri, nameOf(uri))
            }
            else -> null
        }
    }

    private fun nameOf(uri: Uri): String =
        uri.pathSegments?.lastOrNull() ?: uri.lastPathSegment ?: "berkas"

    const val EXTRA_EXTRACT_HERE = "mochiarc_extract_here"
    const val EXTRA_FOLDER_URI = "mochiarc_folder_uri"
}
