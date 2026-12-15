package ru.electrocalc.app.feature.objects.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ru.electrocalc.app.IntentBridge
import ru.electrocalc.app.data.ProjectListItem
import ru.electrocalc.app.data.ProjectRepository
import javax.inject.Inject

@HiltViewModel
class ObjectsViewModel @Inject constructor(
    private val repo: ProjectRepository,
    intentBridge: IntentBridge,
) : ViewModel() {

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    val totalCount: StateFlow<Int> = repo.list
        .map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val items: StateFlow<List<ProjectListItem>> =
        combine(repo.list, _query) { all, q ->
            val s = q.trim().lowercase()
            if (s.isEmpty()) all
            else all.filter {
                it.name.lowercase().contains(s) ||
                        it.address.lowercase().contains(s) ||
                        it.objectType.lowercase().contains(s)
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _toast = MutableStateFlow<String?>(null)
    val toast: StateFlow<String?> = _toast.asStateFlow()

    private val _cloudBusy = MutableStateFlow(false)
    val cloudBusy: StateFlow<Boolean> = _cloudBusy.asStateFlow()

    init {
        // «Открыть с помощью» / «Поделиться»: импортируем пришедший uri
        viewModelScope.launch {
            intentBridge.pending.collect { uri -> importUri(uri) }
        }
    }

    fun setQuery(v: String) { _query.value = v }

    fun importUri(uri: Uri) {
        viewModelScope.launch {
            repo.importFromUri(uri).fold(
                onSuccess = { s ->
                    _toast.value = when {
                        s.ids.size == 1 -> "Импортирован: ${s.names.first()}"
                        else -> "Импортировано объектов: ${s.ids.size}" +
                                if (s.skipped > 0) ", пропущено: ${s.skipped}" else ""
                    }
                },
                onFailure = { e -> _toast.value = "Ошибка импорта: ${e.message}" },
            )
        }
    }

    fun syncCloud() {
        if (_cloudBusy.value) return
        viewModelScope.launch {
            _cloudBusy.value = true
            _toast.value = "Загрузка из облака..."
            repo.syncFromCloud().fold(
                onSuccess = { s ->
                    _toast.value = "Из облака: ${s.ids.size} " +
                            declOf(s.ids.size, "проект", "проекта", "проектов") +
                            if (s.skipped > 0) ", пропущено: ${s.skipped}" else ""
                },
                onFailure = { e -> _toast.value = "Облако: ${e.message}" },
            )
            _cloudBusy.value = false
        }
    }

    fun delete(id: String) {
        viewModelScope.launch { repo.delete(id) }
    }

    fun consumeToast() { _toast.value = null }

    private fun declOf(n: Int, one: String, few: String, many: String): String {
        val m10 = n % 10; val m100 = n % 100
        return when {
            m10 == 1 && m100 != 11 -> one
            m10 in 2..4 && m100 !in 12..14 -> few
            else -> many
        }
    }
}