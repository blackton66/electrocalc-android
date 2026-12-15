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
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ru.electrocalc.app.data.ProjectListItem
import ru.electrocalc.app.data.ProjectRepository
import javax.inject.Inject

@HiltViewModel
class ObjectsViewModel @Inject constructor(
    private val repo: ProjectRepository,
) : ViewModel() {

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    /** Единый поток: список проектов + текущий запрос поиска → отфильтрованный результат. */
    val items: StateFlow<List<ProjectListItem>> =
        combine(repo.list, _query) { all, q ->
            val s = q.trim().lowercase()
            if (s.isEmpty()) all
            else all.filter {
                it.name.lowercase().contains(s) || it.address.lowercase().contains(s)
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _toast = MutableStateFlow<String?>(null)
    val toast: StateFlow<String?> = _toast.asStateFlow()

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

    fun delete(id: String) {
        viewModelScope.launch { repo.delete(id) }
    }

    fun consumeToast() { _toast.value = null }
}