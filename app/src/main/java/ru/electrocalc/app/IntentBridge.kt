package ru.electrocalc.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.IntentCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Мост входящих intent'ов («Открыть с помощью» / «Поделиться») в UI.
 * Канал буферизован: uri, пришедший до создания ViewModel, не теряется.
 */
@Singleton
class IntentBridge @Inject constructor(@ApplicationContext private val ctx: Context) {
    private val _pending = Channel<Uri>(Channel.BUFFERED)
    val pending: Flow<Uri> = _pending.receiveAsFlow()

    fun onIntent(intent: Intent?) {
        if (intent == null) return
        val uri: Uri? = when (intent.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND ->
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
            else -> null
        }
        if (uri != null) _pending.trySend(uri)
    }
}