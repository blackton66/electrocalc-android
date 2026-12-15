package ru.electrocalc.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Держит последний полученный intent для открытия через "Поделиться" из других приложений. */
@Singleton
class IntentBridge @Inject constructor(@ApplicationContext private val ctx: Context) {
    private val _pending = MutableSharedFlow<Uri>(replay = 1)
    val pending: SharedFlow<Uri> = _pending

    fun onIntent(intent: Intent?) {
        val uri = intent?.data ?: return
        val action = intent.action
        if (action == Intent.ACTION_VIEW || action == Intent.ACTION_SEND) {
            _pending.tryEmit(uri)
        }
    }

    fun requestImport(activity: Activity) {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/json"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/json", "text/plain", "*/*"))
        }
        activity.startActivityForResult(intent, REQUEST_IMPORT)
    }

    companion object {
        const val REQUEST_IMPORT = 4101
    }
}